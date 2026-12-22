package se.sundsvall.partyoverview.service.message;

import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.db.ContactRepository;
import se.sundsvall.partyoverview.integration.db.EngagementRepository;
import se.sundsvall.partyoverview.integration.db.model.ContactSource;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.service.customer.CustomerDeletion;
import se.sundsvall.partyoverview.service.model.LockKey;
import se.sundsvall.partyoverview.service.technicallog.TechnicalLogWriter;

import static se.sundsvall.partyoverview.integration.db.model.ContactType.CUSTOMER;
import static se.sundsvall.partyoverview.integration.db.model.Operation.DELETE;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.STALE_MESSAGE_IGNORED;
import static se.sundsvall.partyoverview.service.message.VersionDecision.APPLY_WITH_HISTORY;
import static se.sundsvall.partyoverview.service.message.VersionDecision.MARK_DELETED;
import static se.sundsvall.partyoverview.service.message.VersionDecision.REMOVE;
import static se.sundsvall.partyoverview.service.message.VersionDecision.STALE;

/**
 * Writes a message about an errand, an asset or a contract. Is called in the transaction of {@link MessageWriter}.
 */
@Component
class ObjectMessageWriter {

	private final SourceObjects sourceObjects;
	private final MessageCustomers messageCustomers;
	private final EngagementWriter engagementWriter;
	private final EngagementRepository engagementRepository;
	private final ContactRepository contactRepository;
	private final CustomerDeletion customerDeletion;
	private final TechnicalLogWriter technicalLogWriter;
	private final EntityManager entityManager;

	ObjectMessageWriter(final SourceObjects sourceObjects, final MessageCustomers messageCustomers, final EngagementWriter engagementWriter,
		final EngagementRepository engagementRepository, final ContactRepository contactRepository, final CustomerDeletion customerDeletion,
		final TechnicalLogWriter technicalLogWriter, final EntityManager entityManager) {
		this.sourceObjects = sourceObjects;
		this.messageCustomers = messageCustomers;
		this.engagementWriter = engagementWriter;
		this.engagementRepository = engagementRepository;
		this.contactRepository = contactRepository;
		this.customerDeletion = customerDeletion;
		this.technicalLogWriter = technicalLogWriter;
		this.entityManager = entityManager;
	}

	/**
	 * Writes the message:
	 * <ol>
	 * <li>The object's row in {@code source_object} is locked, or created when it is missing, and the version matrix
	 * decides what the message does. A stale message only writes {@code STALE_MESSAGE_IGNORED}.</li>
	 * <li>Every customer concerned is locked in partyId order, as {@link MessageCustomers#lock} tells. The object's
	 * engagements are read after the locks.</li>
	 * <li>An {@code UPDATE} writes the engagements as {@link EngagementWriter#update} tells. A {@code DELETE} removes all
	 * the object's engagements.</li>
	 * <li>A customer that lost its last engagement, and has no note, no contact person from REST and no {@code CUSTOMER}
	 * data, is to be deleted. The person's contact rows at other customers in the municipality from the sources' other
	 * objects are deleted.</li>
	 * <li>Citizen's answers are written in {@code registry_person}, a person that a customer or a contact row points at
	 * gets a row, and new companies get their profiles. Then the protection level of every locked customer that is not to
	 * be deleted is calculated again.</li>
	 * <li>Last, the customers that are to be deleted are deleted.</li>
	 * </ol>
	 */
	void write(final PreparedMessage prepared) {
		final var write = new WriteState(prepared);
		final var change = prepared.change();
		final var stored = sourceObjects.lock(change, change.objectId());
		final var decision = VersionDecision.decide(stored.orElse(null), change.operation(), change.version());
		if (decision == STALE) {
			logStale(write);
			return;
		}
		final var sourceObject = stored.orElseGet(() -> sourceObjects.create(change, change.objectId()));
		sourceObject.setVersion(change.version());
		sourceObject.setDeleted(change.operation() == DELETE);
		if (decision != MARK_DELETED) {
			writeCustomers(write, decision);
		}
	}

	private void writeCustomers(final WriteState write, final VersionDecision decision) {
		messageCustomers.lock(write);
		writeEngagements(write, decision);
		entityManager.flush();
		final var deletable = write.customersLosingEngagement().stream().filter(customerDeletion::isUnused).toList();
		removeContactRowsElsewhere(write, deletable);
		messageCustomers.writePersons(write);
		messageCustomers.writeProfiles(write);

		entityManager.flush();
		messageCustomers.recalculateProtection(write, deletable);
		customerDeletion.delete(write.context(), deletable);
	}

	private void writeEngagements(final WriteState write, final VersionDecision decision) {
		final var change = write.change();
		final var engagements = engagementRepository.findByMunicipalityIdAndObjectTypeAndObjectIdAndSource(change.municipalityId(), change.objectType(),
			change.objectId(), change.source());
		engagements.forEach(write::concerns);
		if (decision == REMOVE) {
			engagements.forEach(engagement -> engagementWriter.remove(write, engagement));
		} else {
			engagementWriter.update(write, engagements, decision == APPLY_WITH_HISTORY);
		}
	}

	/**
	 * Logs a stale message for its customer parties, or, for a {@code DELETE}, which has none, for the customers with an
	 * engagement in the object.
	 */
	private void logStale(final WriteState write) {
		final var change = write.change();
		final var partyIds = change.operation() == DELETE
			? messageCustomers.keysWithEngagement(change).stream().map(LockKey::partyId)
			: write.prepared().customers().stream().map(customerParty -> customerParty.party().partyId());
		partyIds.forEach(partyId -> technicalLogWriter.logStale(write.context(), change.municipalityId(), partyId));
	}

	/**
	 * Deletes the contact rows of the persons whose customers are deleted at other customers in the municipality, from
	 * the sources' other objects, and logs the removal per customer and source. The rows are locked before
	 * {@code registry_person}, in the same order as a message that replaces an engagement's contact rows.
	 */
	private void removeContactRowsElsewhere(final WriteState write, final List<CustomerEntity> deletable) {
		if (deletable.isEmpty()) {
			return;
		}
		final var change = write.change();
		final var customerIds = deletable.stream().map(CustomerEntity::getId).toList();
		final var partyIds = deletable.stream().map(CustomerEntity::getPartyId).toList();
		customerDeletion.removeContactRows(write.context(), change.municipalityId(), contactRepository.findRowsOfPersons(partyIds, change.municipalityId(),
			ContactSource.ALL, customerIds, change.objectType(), change.objectId(), change.source()));
	}
}
