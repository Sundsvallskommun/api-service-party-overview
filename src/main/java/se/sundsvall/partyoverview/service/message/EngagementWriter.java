package se.sundsvall.partyoverview.service.message;

import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.db.ContactRepository;
import se.sundsvall.partyoverview.integration.db.EngagementHistoryRepository;
import se.sundsvall.partyoverview.integration.db.EngagementRepository;
import se.sundsvall.partyoverview.integration.db.EngagementRoleRepository;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.AddressType;
import se.sundsvall.partyoverview.integration.db.model.ContactEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementHistoryEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementRoleEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementRoleId;
import se.sundsvall.partyoverview.service.message.PreparedMessage.ContactPerson;
import se.sundsvall.partyoverview.service.model.ObjectChange;
import se.sundsvall.partyoverview.service.model.PartyChange;
import se.sundsvall.partyoverview.service.technicallog.TechnicalLogWriter;
import se.sundsvall.partyoverview.service.util.EmbeddableCopyUtil;

import static se.sundsvall.partyoverview.integration.db.model.AddressType.INVOICE_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POSTAL_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.VISITING_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.ContactType.CONTACT_PERSON;
import static se.sundsvall.partyoverview.integration.db.model.ContactType.CUSTOMER;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.ENGAGEMENT_CREATED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.ENGAGEMENT_REMOVED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.ENGAGEMENT_UPDATED;
import static se.sundsvall.partyoverview.service.util.EmbeddableCopyUtil.copyOf;
import static se.sundsvall.partyoverview.service.util.LogValueUtil.loggable;

/**
 * Creates, updates and removes the customers' engagements in the errand, asset or contract of a message, with their
 * roles, history and contact rows. Is called in the transaction of {@link MessageWriter}, when the customers are
 * locked.
 */
@Component
class EngagementWriter {

	private static final Logger LOG = LoggerFactory.getLogger(EngagementWriter.class);
	private static final List<AddressType> CONTACT_ADDRESS_TYPES = List.of(POSTAL_ADDRESS, VISITING_ADDRESS, INVOICE_ADDRESS);

	private final EngagementRepository engagementRepository;
	private final EngagementRoleRepository engagementRoleRepository;
	private final EngagementHistoryRepository engagementHistoryRepository;
	private final ContactRepository contactRepository;
	private final MessageCustomers messageCustomers;
	private final TechnicalLogWriter technicalLogWriter;
	private final EntityManager entityManager;

	EngagementWriter(final EngagementRepository engagementRepository, final EngagementRoleRepository engagementRoleRepository,
		final EngagementHistoryRepository engagementHistoryRepository, final ContactRepository contactRepository, final MessageCustomers messageCustomers,
		final TechnicalLogWriter technicalLogWriter, final EntityManager entityManager) {
		this.engagementRepository = engagementRepository;
		this.engagementRoleRepository = engagementRoleRepository;
		this.engagementHistoryRepository = engagementHistoryRepository;
		this.contactRepository = contactRepository;
		this.messageCustomers = messageCustomers;
		this.technicalLogWriter = technicalLogWriter;
		this.entityManager = entityManager;
	}

	/**
	 * Creates or updates each customer party's engagement, with its roles, history and contact rows, and the customer's
	 * name and addresses when the message is newer. Removes the engagements of the customers that are no longer parties,
	 * except those whose party has a role without classification.
	 *
	 * @param write       the write of the message
	 * @param engagements the object's engagements
	 * @param withHistory true if the message's activities are written on every engagement, and false if they are only
	 *                    written on new engagements
	 */
	void update(final WriteState write, final List<EngagementEntity> engagements, final boolean withHistory) {
		final var existing = new HashMap<String, EngagementEntity>();
		final var retainedPartyIds = new HashSet<String>();
		for (final var engagement : engagements) {
			final var customer = engagement.getCustomer();
			if (write.isParty(customer)) {
				existing.put(customer.getId(), engagement);
			} else if (write.prepared().retainablePartyIds().contains(customer.getPartyId())) {
				retainedPartyIds.add(customer.getPartyId());
				final var objectId = loggable(write.change().objectId());
				LOG.warn("An engagement in the object {} from {} is kept unchanged, since its party has a role without classification", objectId, write.change().source());
			} else {
				remove(write, engagement);
			}
		}
		// A party that keeps its engagement is not also a contact person in the other customers' engagements
		final var contactPersons = write.prepared().contactPersons().stream()
			.filter(contact -> contact.party().partyId() == null || !retainedPartyIds.contains(contact.party().partyId()))
			.toList();

		for (final var customerParty : write.prepared().customers()) {
			final var customer = write.customerOf(customerParty);
			final var stored = existing.get(customer.getId());
			final var engagement = stored == null ? create(write, customer, customerParty.party()) : replace(write, stored, customerParty.party());
			writeRoles(engagement, customerParty.party());
			if (stored == null || withHistory) {
				writeHistory(engagement, write.change());
			}
			writeContacts(write, engagement, customerParty.party(), contactPersons);
			messageCustomers.writeNameAndAddresses(write, customer, customerParty.party());
		}
	}

	/**
	 * Removes an engagement. The database's cascade deletes its roles, history and contact rows.
	 */
	void remove(final WriteState write, final EngagementEntity engagement) {
		final var customer = engagement.getCustomer();
		engagementRepository.delete(engagement);
		write.lostEngagement(customer);
		technicalLogWriter.log(write.context(), customer, ENGAGEMENT_REMOVED);
	}

	private EngagementEntity create(final WriteState write, final CustomerEntity customer, final PartyChange party) {
		final var engagement = EngagementEntity.create().withCustomer(customer);
		fill(engagement, write.change(), party);
		engagementRepository.save(engagement);
		technicalLogWriter.log(write.context(), customer, ENGAGEMENT_CREATED);
		return engagement;
	}

	/**
	 * Gives an existing engagement the message's values, and deletes the roles and contact rows that the message replaces.
	 */
	private EngagementEntity replace(final WriteState write, final EngagementEntity engagement, final PartyChange party) {
		fill(engagement, write.change(), party);
		engagementRoleRepository.deleteAllByEngagementId(engagement.getId());
		contactRepository.deleteAllByEngagementId(engagement.getId());
		technicalLogWriter.log(write.context(), engagement.getCustomer(), ENGAGEMENT_UPDATED);
		return engagement;
	}

	private static void fill(final EngagementEntity engagement, final ObjectChange change, final PartyChange party) {
		engagement
			.withMunicipalityId(change.municipalityId())
			.withNamespace(change.namespace())
			.withObjectType(change.objectType())
			.withSource(change.source())
			.withObjectId(change.objectId())
			.withReference(change.reference())
			.withCategory(change.category())
			.withTitle(change.title())
			.withStatus(change.status())
			.withPartyProtection(party.protection())
			.withValidFrom(change.validFrom())
			.withValidTo(change.validTo())
			.withSourceCreated(change.sourceCreated())
			.withSourceModified(change.sourceModified());
	}

	/**
	 * Writes the party's roles, each once as it is spelled. The empty role, which only classifies a party without roles,
	 * is not written.
	 */
	private void writeRoles(final EngagementEntity engagement, final PartyChange party) {
		party.roles().stream()
			.filter(role -> !role.isEmpty())
			.distinct()
			.forEach(role -> entityManager.persist(EngagementRoleEntity.create()
				.withId(EngagementRoleId.create().withRole(role))
				.withEngagement(engagement)));
	}

	private void writeHistory(final EngagementEntity engagement, final ObjectChange change) {
		engagementHistoryRepository.saveAll(change.activities().stream()
			.map(activity -> EngagementHistoryEntity.create()
				.withEngagement(engagement)
				.withType(activity.type())
				.withDescription(activity.description())
				.withPerformedByType(activity.performedByType())
				.withPerformedBy(activity.performedBy())
				.withOccurred(activity.occurred()))
			.toList());
	}

	private void writeContacts(final WriteState write, final EngagementEntity engagement, final PartyChange party, final List<ContactPerson> contactPersons) {
		final var rows = new ArrayList<ContactEntity>();
		if (!party.channels().isEmpty()) {
			rows.add(contactRow(engagement)
				.withContactType(CUSTOMER)
				.withChannels(copyOf(party.channels())));
		}
		contactPersons.forEach(contactPerson -> rows.add(contactPersonRow(engagement, contactPerson)));
		contactRepository.saveAll(rows);
		contactPersons.stream()
			.map(contactPerson -> contactPerson.protection().registryPartyId())
			.filter(Objects::nonNull)
			.forEach(write::contactPointsAt);
	}

	private static ContactEntity contactPersonRow(final EngagementEntity engagement, final ContactPerson contactPerson) {
		final var contact = contactPerson.party();
		return contactRow(engagement)
			.withContactType(CONTACT_PERSON)
			.withPartyId(contact.partyId())
			.withRegistryPartyId(contactPerson.protection().registryPartyId())
			.withFallbackProtection(contactPerson.protection().fallbackProtection())
			.withPartyProtection(contact.protection())
			.withName(contact.name())
			.withRole(contactPerson.role())
			.withAddress(contactAddress(contact.addresses()))
			.withChannels(copyOf(contact.channels()));
	}

	private static ContactEntity contactRow(final EngagementEntity engagement) {
		return ContactEntity.create()
			.withCustomer(engagement.getCustomer())
			.withEngagement(engagement)
			.withNamespace(engagement.getNamespace())
			.withSource(engagement.getSource());
	}

	/**
	 * @return a copy of the first postal address, or else the first visiting address, or else the first invoice address,
	 *         or null when the party has none of them
	 */
	private static AddressEmbeddable contactAddress(final List<AddressEmbeddable> addresses) {
		return CONTACT_ADDRESS_TYPES.stream()
			.flatMap(type -> addresses.stream().filter(address -> address.getAddressType() == type).limit(1))
			.findFirst()
			.map(EmbeddableCopyUtil::copyOf)
			.orElse(null);
	}
}
