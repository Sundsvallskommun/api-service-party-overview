package se.sundsvall.partyoverview.service.message;

import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.db.ContactRepository;
import se.sundsvall.partyoverview.integration.db.CustomerAssertedProtectionRepository;
import se.sundsvall.partyoverview.integration.db.model.ContactEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerAssertedProtectionEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.service.customer.CustomerDeletion;
import se.sundsvall.partyoverview.service.model.ObjectChange;
import se.sundsvall.partyoverview.service.model.PartyChange;
import se.sundsvall.partyoverview.service.technicallog.TechnicalLogWriter;

import static se.sundsvall.partyoverview.integration.db.model.ContactType.CUSTOMER;
import static se.sundsvall.partyoverview.integration.db.model.Operation.DELETE;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CUSTOMER_UPDATED;
import static se.sundsvall.partyoverview.service.message.VersionDecision.STALE;
import static se.sundsvall.partyoverview.service.util.EmbeddableCopyUtil.copyOf;

/**
 * Writes a {@code CUSTOMER} message, which is about its only party, the customer. Its version is kept in
 * {@code source_object} under the customer's partyId. Is called in the transaction of {@link MessageWriter}.
 */
@Component
class CustomerMessageWriter {

	private final SourceObjects sourceObjects;
	private final MessageCustomers messageCustomers;
	private final CustomerAssertedProtectionRepository customerAssertedProtectionRepository;
	private final ContactRepository contactRepository;
	private final CustomerDeletion customerDeletion;
	private final TechnicalLogWriter technicalLogWriter;
	private final EntityManager entityManager;

	CustomerMessageWriter(final SourceObjects sourceObjects, final MessageCustomers messageCustomers,
		final CustomerAssertedProtectionRepository customerAssertedProtectionRepository, final ContactRepository contactRepository,
		final CustomerDeletion customerDeletion, final TechnicalLogWriter technicalLogWriter, final EntityManager entityManager) {
		this.sourceObjects = sourceObjects;
		this.messageCustomers = messageCustomers;
		this.customerAssertedProtectionRepository = customerAssertedProtectionRepository;
		this.contactRepository = contactRepository;
		this.customerDeletion = customerDeletion;
		this.technicalLogWriter = technicalLogWriter;
		this.entityManager = entityManager;
	}

	/**
	 * Writes an {@code UPDATE}. The customer is locked, or created when it is missing. The source's protection, the name
	 * and addresses when the message is newer, and the customer's own contact row from the source are written before the
	 * protection level is calculated again.
	 */
	void update(final PreparedMessage prepared) {
		final var write = new WriteState(prepared);
		final var change = prepared.change();
		final var customerParty = prepared.customers().getFirst();
		final var party = customerParty.party();
		final var stored = sourceObjects.lock(change, party.partyId());
		if (VersionDecision.decide(stored.orElse(null), change.operation(), change.version()) == STALE) {
			logStale(write, party.partyId());
			return;
		}
		final var sourceObject = stored.orElseGet(() -> sourceObjects.create(change, party.partyId()));
		sourceObject.setVersion(change.version());
		sourceObject.setDeleted(false);

		messageCustomers.lock(write);
		final var customer = write.customerOf(customerParty);
		writeAssertedProtection(customer, change.source(), party.protection());
		messageCustomers.writeNameAndAddresses(write, customer, party);
		replaceOwnContactRow(change, customer, party);
		technicalLogWriter.log(write.context(), customer, CUSTOMER_UPDATED);
		messageCustomers.writePersons(write);
		messageCustomers.writeProfiles(write);

		entityManager.flush();
		messageCustomers.recalculateProtection(write, List.of());
	}

	/**
	 * Writes a {@code DELETE}. Every source's row for the customer in {@code source_object} is locked before the
	 * customer. The message is stale only when its version is lower than the source's row, also when the row is a
	 * tombstone ({@link VersionDecision#isStaleCustomerDelete}). A {@code DELETE} that is not stale gives the source's row
	 * the message's version, or creates it as a tombstone when it is missing, before the customer is locked as in an
	 * {@code UPDATE}. {@link CustomerDeletion#deletePerson} then deletes the person's contact rows at the other customers
	 * in the municipality, from every source, also when the person is no customer, makes every source's row a tombstone
	 * and last deletes the customer, if it exists. A tombstone stops an older {@code CUSTOMER UPDATE} from creating the
	 * customer again.
	 *
	 * @throws PessimisticLockingFailureException if another source's row for the customer was committed after the rows
	 *                                            were locked, so that {@code DeadlockRetry} runs the transaction again
	 *                                            and locks that row too
	 */
	void delete(final PreparedMessage prepared) {
		final var write = new WriteState(prepared);
		final var change = prepared.change();
		final var partyId = prepared.customers().getFirst().party().partyId();
		final var rows = sourceObjects.lockAllOfCustomer(change.municipalityId(), partyId);
		final var stored = rows.stream().filter(row -> change.source().equals(row.getSource())).findFirst();
		if (VersionDecision.isStaleCustomerDelete(stored.orElse(null), change.version())) {
			logStale(write, partyId);
			return;
		}
		stored.ifPresentOrElse(row -> row.setVersion(change.version()), () -> rows.add(sourceObjects.create(change, partyId)));
		customerDeletion.deletePerson(write.context(), change.municipalityId(), partyId, rows);
	}

	private void logStale(final WriteState write, final String partyId) {
		technicalLogWriter.logStale(write.context(), write.change().municipalityId(), partyId);
	}

	/**
	 * Sets the source's row in {@code customer_asserted_protection} to the protection, or deletes the row when the
	 * message states none. Another source's row is left as it is.
	 */
	private void writeAssertedProtection(final CustomerEntity customer, final String source, final ProtectionLevel protection) {
		final var existing = customerAssertedProtectionRepository.findByCustomerIdAndSource(customer.getId(), source);
		if (protection == null) {
			existing.ifPresent(customerAssertedProtectionRepository::delete);
			return;
		}
		existing.ifPresentOrElse(row -> row.setProtection(protection), () -> customerAssertedProtectionRepository.save(CustomerAssertedProtectionEntity.create()
			.withCustomer(customer)
			.withSource(source)
			.withProtection(protection)));
	}

	/**
	 * Replaces the customer's own contact row from the message's source, the one without an engagement, with a row that
	 * has the party's channels and the message's namespace, or none when the party has no channels. The rows of the
	 * engagements, of other sources, of LegalEntity and from REST are left as they are.
	 */
	private void replaceOwnContactRow(final ObjectChange change, final CustomerEntity customer, final PartyChange party) {
		contactRepository.deleteAllByCustomerIdAndSourceWithoutEngagement(customer.getId(), change.source());
		if (!party.channels().isEmpty()) {
			contactRepository.save(ContactEntity.create()
				.withCustomer(customer)
				.withNamespace(change.namespace())
				.withSource(change.source())
				.withContactType(CUSTOMER)
				.withChannels(copyOf(party.channels())));
		}
	}
}
