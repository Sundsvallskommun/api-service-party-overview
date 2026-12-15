package se.sundsvall.partyoverview.service.message;

import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.partyoverview.integration.db.ContactRepository;
import se.sundsvall.partyoverview.integration.db.CustomerAddressRepository;
import se.sundsvall.partyoverview.integration.db.CustomerAssertedProtectionRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.EngagementHistoryRepository;
import se.sundsvall.partyoverview.integration.db.EngagementRepository;
import se.sundsvall.partyoverview.integration.db.EngagementRoleRepository;
import se.sundsvall.partyoverview.integration.db.NoteRepository;
import se.sundsvall.partyoverview.integration.db.SourceObjectRepository;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.AddressType;
import se.sundsvall.partyoverview.integration.db.model.ChannelEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ContactEntity;
import se.sundsvall.partyoverview.integration.db.model.ContactSource;
import se.sundsvall.partyoverview.integration.db.model.CustomerAddressEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerAssertedProtectionEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementHistoryEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementRoleEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementRoleId;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.integration.db.model.SourceObjectEntity;
import se.sundsvall.partyoverview.service.TechnicalLogService;
import se.sundsvall.partyoverview.service.enterprise.EnterpriseProfileService;
import se.sundsvall.partyoverview.service.message.PreparedMessage.ContactPerson;
import se.sundsvall.partyoverview.service.message.PreparedMessage.CustomerParty;
import se.sundsvall.partyoverview.service.message.PreparedMessage.NewCustomer;
import se.sundsvall.partyoverview.service.model.FetchedProfile;
import se.sundsvall.partyoverview.service.model.LogContext;
import se.sundsvall.partyoverview.service.model.ObjectChange;
import se.sundsvall.partyoverview.service.model.PartyChange;
import se.sundsvall.partyoverview.service.protection.ProtectionService;

import static java.util.Comparator.comparing;
import static org.springframework.transaction.annotation.Propagation.MANDATORY;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.CITIZEN_TYPES;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.INVOICE_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POSTAL_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.VISITING_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.ContactSource.REST;
import static se.sundsvall.partyoverview.integration.db.model.ContactType.CONTACT_PERSON;
import static se.sundsvall.partyoverview.integration.db.model.ContactType.CUSTOMER;
import static se.sundsvall.partyoverview.integration.db.model.Operation.DELETE;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CONTACT_REMOVED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CUSTOMER_CREATED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CUSTOMER_DELETED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CUSTOMER_UPDATED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.ENGAGEMENT_CREATED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.ENGAGEMENT_REMOVED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.ENGAGEMENT_UPDATED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.PROTECTION_CHANGED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.STALE_MESSAGE_IGNORED;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.ENTERPRISE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;
import static se.sundsvall.partyoverview.service.message.VersionDecision.APPLY_WITH_HISTORY;
import static se.sundsvall.partyoverview.service.message.VersionDecision.MARK_DELETED;
import static se.sundsvall.partyoverview.service.message.VersionDecision.REMOVE;
import static se.sundsvall.partyoverview.service.message.VersionDecision.STALE;

/**
 * Writes a prepared message, in a transaction that the caller has started with READ COMMITTED. Calls no integration.
 * <p>
 * A message about an errand, an asset or a contract:
 * <ol>
 * <li>The object's row in {@code source_object} is locked, or created when it is missing, and the version matrix
 * decides what the message does. A stale message only writes {@code STALE_MESSAGE_IGNORED}.</li>
 * <li>Every customer concerned is locked in partyId order: the message's customer parties, which are created when they
 * are missing, and, only when they exist, the customers with an engagement in the object, the contact persons that are
 * customers and the customers that point at a person that Citizen answered for. The object's engagements are read
 * after the locks.</li>
 * <li>An {@code UPDATE} creates or updates each customer party's engagement, with its roles, history and contact rows,
 * and the customer's name and addresses from the sources when the message is newer. It removes the engagements of the
 * customers that are no longer parties, except those whose party has a role without classification. A {@code DELETE}
 * removes all the
 * object's engagements.</li>
 * <li>A customer that lost its last engagement, and has no note, no contact person from REST and no {@code CUSTOMER}
 * data, is to be deleted. The person's contact rows at other customers in the municipality from the sources' other
 * objects are deleted.</li>
 * <li>Citizen's answers are written in {@code registry_person}, a person that a customer or a contact row points at
 * gets a row, and new companies get their profiles. Then the protection level of every locked customer that is not to
 * be deleted is calculated again.</li>
 * <li>Last, the customers that are to be deleted are deleted.</li>
 * </ol>
 * A {@code CUSTOMER} message is about its only party, the customer, and its version is kept under the customer's
 * partyId. An {@code UPDATE} creates or updates the customer with the source's protection, name and addresses, and own
 * contact row. A {@code DELETE} deletes the customer and the person's contact rows at other customers, from every
 * source, and makes every source's row for the customer in {@code source_object} a tombstone.
 * <p>
 * Every outcome is written in the technical log, which marks the customer for indexing.
 */
@Component
@Transactional(propagation = MANDATORY)
class MessageWriter {

	private static final Logger LOG = LoggerFactory.getLogger(MessageWriter.class);
	private static final List<AddressType> CONTACT_ADDRESS_TYPES = List.of(POSTAL_ADDRESS, VISITING_ADDRESS, INVOICE_ADDRESS);
	private static final Comparator<LockKey> LOCK_ORDER = comparing(LockKey::partyId).thenComparing(LockKey::municipalityId);

	private final SourceObjectRepository sourceObjectRepository;
	private final CustomerRepository customerRepository;
	private final CustomerAddressRepository customerAddressRepository;
	private final EngagementRepository engagementRepository;
	private final EngagementRoleRepository engagementRoleRepository;
	private final EngagementHistoryRepository engagementHistoryRepository;
	private final ContactRepository contactRepository;
	private final NoteRepository noteRepository;
	private final CustomerAssertedProtectionRepository customerAssertedProtectionRepository;
	private final ProtectionService protectionService;
	private final EnterpriseProfileService enterpriseProfileService;
	private final TechnicalLogService technicalLogService;
	private final EntityManager entityManager;

	MessageWriter(final SourceObjectRepository sourceObjectRepository, final CustomerRepository customerRepository,
		final CustomerAddressRepository customerAddressRepository, final EngagementRepository engagementRepository,
		final EngagementRoleRepository engagementRoleRepository, final EngagementHistoryRepository engagementHistoryRepository,
		final ContactRepository contactRepository, final NoteRepository noteRepository,
		final CustomerAssertedProtectionRepository customerAssertedProtectionRepository, final ProtectionService protectionService,
		final EnterpriseProfileService enterpriseProfileService, final TechnicalLogService technicalLogService, final EntityManager entityManager) {
		this.sourceObjectRepository = sourceObjectRepository;
		this.customerRepository = customerRepository;
		this.customerAddressRepository = customerAddressRepository;
		this.engagementRepository = engagementRepository;
		this.engagementRoleRepository = engagementRoleRepository;
		this.engagementHistoryRepository = engagementHistoryRepository;
		this.contactRepository = contactRepository;
		this.noteRepository = noteRepository;
		this.customerAssertedProtectionRepository = customerAssertedProtectionRepository;
		this.protectionService = protectionService;
		this.enterpriseProfileService = enterpriseProfileService;
		this.technicalLogService = technicalLogService;
		this.entityManager = entityManager;
	}

	/**
	 * Writes the message. Must be called in a transaction with READ COMMITTED, which a deadlock, a lock timeout or a
	 * duplicate key from a row that another transaction created at the same time must run again.
	 *
	 * @param prepared the message, with Citizen's and LegalEntity's answers
	 */
	public void apply(final PreparedMessage prepared) {
		final var change = prepared.change();
		if (change.objectType() != ObjectType.CUSTOMER) {
			applyObject(prepared);
		} else if (change.operation() == DELETE) {
			deleteCustomer(prepared);
		} else {
			updateCustomer(prepared);
		}
	}

	private void applyObject(final PreparedMessage prepared) {
		final var change = prepared.change();
		final var stored = sourceObjectRepository.findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdAndSource(change.municipalityId(), change.objectType(),
			change.objectId(), change.source());
		final var decision = VersionDecision.decide(stored.orElse(null), change.operation(), change.version());
		final var write = new WriteState(prepared, LogContext.of(change));
		if (decision == STALE) {
			logStale(write);
			return;
		}
		final var sourceObject = stored.orElseGet(() -> createSourceObject(change, change.objectId()));
		if (decision == MARK_DELETED) {
			sourceObject.setVersion(change.version());
			sourceObject.setDeleted(true);
			return;
		}

		lockCustomers(write);
		final var engagements = engagementRepository.findByMunicipalityIdAndObjectTypeAndObjectIdAndSource(change.municipalityId(), change.objectType(),
			change.objectId(), change.source());
		engagements.forEach(engagement -> write.objectCustomerIds.add(engagement.getCustomer().getId()));
		if (decision == REMOVE) {
			engagements.forEach(engagement -> removeEngagement(write, engagement));
		} else {
			updateEngagements(write, engagements, decision == APPLY_WITH_HISTORY);
		}
		entityManager.flush();
		final var deletable = deletableCustomers(write);
		removeContactRowsElsewhere(write, deletable);
		writePersons(write);
		writeProfiles(write);

		entityManager.flush();
		recalculateProtection(write, deletable);
		sourceObject.setVersion(change.version());
		sourceObject.setDeleted(decision == REMOVE);
		deleteCustomers(write, deletable);
	}

	/**
	 * Writes a {@code CUSTOMER UPDATE}, whose version is kept in {@code source_object} under the customer's partyId. The
	 * customer is locked, or created when it is missing. The source's protection, the name and addresses when the message
	 * is newer, and the customer's own contact row from the source are written before the protection level is calculated
	 * again.
	 */
	private void updateCustomer(final PreparedMessage prepared) {
		final var change = prepared.change();
		final var party = prepared.customers().getFirst().party();
		final var stored = sourceObjectRepository.findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdAndSource(change.municipalityId(), ObjectType.CUSTOMER,
			party.partyId(), change.source());
		final var write = new WriteState(prepared, LogContext.of(change));
		if (VersionDecision.decide(stored.orElse(null), change.operation(), change.version()) == STALE) {
			logStale(write);
			return;
		}
		final var sourceObject = stored.orElseGet(() -> createSourceObject(change, party.partyId()));

		lockCustomers(write);
		final var customer = write.customersByPartyId.get(party.partyId());
		writeAssertedProtection(customer, change.source(), party.protection());
		writeNameAndAddresses(write, customer, party);
		replaceOwnContactRow(write, customer, party);
		technicalLogService.log(write.context, customer, CUSTOMER_UPDATED);
		writePersons(write);
		writeProfiles(write);

		entityManager.flush();
		recalculateProtection(write, List.of());
		sourceObject.setVersion(change.version());
		sourceObject.setDeleted(false);
	}

	/**
	 * Writes a {@code CUSTOMER DELETE}. Every source's row for the customer in {@code source_object} is locked before the
	 * customer. The message is stale only when its version is lower than the source's row, also when the row is a
	 * tombstone ({@link VersionDecision#isStaleCustomerDelete}). A {@code DELETE} that is not stale creates the
	 * source's row as a tombstone when it is missing, before the customer is locked as in an {@code UPDATE}. It then
	 * deletes the person's contact rows at the other customers in the municipality, from every source, also when the
	 * person is no customer, makes every source's row a tombstone, the source's own with the message's version, and last
	 * deletes the customer, if it exists. A tombstone stops an older {@code CUSTOMER UPDATE} from creating the customer
	 * again.
	 *
	 * @throws PessimisticLockingFailureException if another source's row for the customer was committed after the rows
	 *                                            were locked, so that {@code DeadlockRetry} runs the transaction again
	 *                                            and locks that row too
	 */
	private void deleteCustomer(final PreparedMessage prepared) {
		final var change = prepared.change();
		final var partyId = prepared.customers().getFirst().party().partyId();
		final var sourceObjects = new ArrayList<>(sourceObjectRepository.findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdOrderBySource(
			change.municipalityId(), ObjectType.CUSTOMER, partyId));
		final var stored = sourceObjects.stream().filter(row -> change.source().equals(row.getSource())).findFirst();
		final var write = new WriteState(prepared, LogContext.of(change));
		if (VersionDecision.isStaleCustomerDelete(stored.orElse(null), change.version())) {
			logStale(write);
			return;
		}
		if (stored.isEmpty()) {
			sourceObjects.add(createSourceObject(change, partyId));
		}
		final var customer = customerRepository.findForUpdateByMunicipalityIdAndPartyId(change.municipalityId(), partyId);
		if (sourceObjectRepository.countByMunicipalityIdAndObjectTypeAndObjectId(change.municipalityId(), ObjectType.CUSTOMER, partyId) != sourceObjects.size()) {
			throw new PessimisticLockingFailureException("Another source's CUSTOMER row was committed while the customer was being deleted");
		}
		removeContactRows(write, contactRepository.findRowsOfPersonAtOtherCustomers(partyId, change.municipalityId()));
		sourceObjects.forEach(row -> row.setDeleted(true));
		stored.ifPresent(row -> row.setVersion(change.version()));
		customer.ifPresent(deleted -> deleteCustomers(write, List.of(deleted)));
	}

	private SourceObjectEntity createSourceObject(final ObjectChange change, final String objectId) {
		return sourceObjectRepository.saveAndFlush(SourceObjectEntity.create()
			.withMunicipalityId(change.municipalityId())
			.withObjectType(change.objectType())
			.withObjectId(objectId)
			.withSource(change.source())
			.withVersion(change.version())
			.withDeleted(change.operation() == DELETE));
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
	private void replaceOwnContactRow(final WriteState write, final CustomerEntity customer, final PartyChange party) {
		contactRepository.deleteAllByCustomerIdAndSourceWithoutEngagement(customer.getId(), write.change.source());
		if (!party.channels().isEmpty()) {
			contactRepository.save(ContactEntity.create()
				.withCustomer(customer)
				.withNamespace(write.change.namespace())
				.withSource(write.change.source())
				.withContactType(CUSTOMER)
				.withChannels(copyOf(party.channels())));
		}
	}

	private void logStale(final WriteState write) {
		final var change = write.change;
		if (change.operation() == DELETE && change.objectType() != ObjectType.CUSTOMER) {
			engagementRepository.findCustomerKeysByObject(change.municipalityId(), change.objectType(), change.objectId(), change.source())
				.forEach(key -> technicalLogService.log(write.context, null, key.getMunicipalityId(), key.getPartyId(), STALE_MESSAGE_IGNORED, null));
			return;
		}
		write.prepared.customers().forEach(customer -> technicalLogService.log(write.context, null, change.municipalityId(), customer.party().partyId(),
			STALE_MESSAGE_IGNORED, null));
	}

	private void lockCustomers(final WriteState write) {
		final var change = write.change;
		final var municipalityId = change.municipalityId();
		final var customerParties = new HashMap<LockKey, CustomerParty>();
		write.prepared.customers().forEach(customer -> customerParties.put(new LockKey(municipalityId, customer.party().partyId()), customer));

		final var keys = new TreeSet<>(LOCK_ORDER);
		keys.addAll(customerParties.keySet());
		if (change.objectType() != ObjectType.CUSTOMER) {
			engagementRepository.findCustomerKeysByObject(municipalityId, change.objectType(), change.objectId(), change.source())
				.forEach(key -> keys.add(new LockKey(key.getMunicipalityId(), key.getPartyId())));
		}
		write.prepared.contactPersons().stream()
			.map(contact -> contact.party().partyId())
			.filter(Objects::nonNull)
			.forEach(partyId -> keys.add(new LockKey(municipalityId, partyId)));
		if (!write.prepared.registryAnswers().isEmpty()) {
			customerRepository.findKeysByRegistryPartyIdIn(write.prepared.registryAnswers().keySet())
				.forEach(key -> keys.add(new LockKey(key.getMunicipalityId(), key.getPartyId())));
		}

		for (final var key : keys) {
			final var customerParty = customerParties.get(key);
			final var customer = customerRepository.findForUpdateByMunicipalityIdAndPartyId(key.municipalityId(), key.partyId())
				.or(() -> Optional.ofNullable(customerParty).map(party -> create(write, party)));
			customer.ifPresent(locked -> {
				write.lockedCustomers.add(locked);
				if (customerParty != null) {
					write.customersByPartyId.put(key.partyId(), locked);
					write.objectCustomerIds.add(locked.getId());
				}
			});
		}
	}

	private CustomerEntity create(final WriteState write, final CustomerParty customerParty) {
		final var party = customerParty.party();
		final var newCustomer = customerParty.newCustomer();
		final var customer = CustomerEntity.create()
			.withMunicipalityId(write.change.municipalityId())
			.withPartyId(party.partyId())
			.withPartyType(party.partyType())
			.withProtectionLevel(UNKNOWN);
		if (newCustomer != null) {
			customer.withRegistryPartyId(newCustomer.registryPartyId()).withRegistryPartyUnknown(newCustomer.registryPartyUnknown());
		} else if (party.partyType() == ENTERPRISE) {
			// The company existed when the message was prepared, so it was never checked for being a sole trader
			customer.withRegistryPartyUnknown(true);
		} else {
			customer.withRegistryPartyId(party.partyId());
		}
		customerRepository.saveAndFlush(customer);
		write.createdCustomers.put(customer.getId(), customerParty);
		technicalLogService.log(write.context, customer, CUSTOMER_CREATED);
		return customer;
	}

	private void updateEngagements(final WriteState write, final List<EngagementEntity> engagements, final boolean withHistory) {
		final var byCustomerId = new HashMap<String, EngagementEntity>();
		final var retainedPartyIds = new HashSet<String>();
		for (final var engagement : engagements) {
			final var customer = engagement.getCustomer();
			if (write.customersByPartyId.containsKey(customer.getPartyId())) {
				byCustomerId.put(customer.getId(), engagement);
			} else if (write.prepared.retainablePartyIds().contains(customer.getPartyId())) {
				retainedPartyIds.add(customer.getPartyId());
				LOG.warn("An engagement in the object {} from {} is kept unchanged, since its party has a role without classification", write.change.objectId(),
					write.change.source());
			} else {
				removeEngagement(write, engagement);
			}
		}
		final var contactPersons = write.prepared.contactPersons().stream()
			.filter(contact -> contact.party().partyId() == null || !retainedPartyIds.contains(contact.party().partyId()))
			.toList();

		for (final var customerParty : write.prepared.customers()) {
			final var customer = write.customersByPartyId.get(customerParty.party().partyId());
			final var existing = byCustomerId.get(customer.getId());
			final var engagement = existing != null ? existing : EngagementEntity.create().withCustomer(customer);
			fill(engagement, write.change, customerParty.party());
			if (existing == null) {
				engagementRepository.save(engagement);
				technicalLogService.log(write.context, customer, ENGAGEMENT_CREATED);
			} else {
				engagementRoleRepository.deleteAllByEngagementId(engagement.getId());
				contactRepository.deleteAllByEngagementId(engagement.getId());
				technicalLogService.log(write.context, customer, ENGAGEMENT_UPDATED);
			}
			writeRoles(engagement, customerParty.party());
			if (existing == null || withHistory) {
				writeHistory(engagement, write.change);
			}
			writeContacts(write, customer, engagement, customerParty.party(), contactPersons);
			writeNameAndAddresses(write, customer, customerParty.party());
		}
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

	private void writeContacts(final WriteState write, final CustomerEntity customer, final EngagementEntity engagement, final PartyChange party,
		final List<ContactPerson> contactPersons) {
		final var rows = new ArrayList<ContactEntity>();
		if (!party.channels().isEmpty()) {
			rows.add(contactRow(write, customer, engagement)
				.withContactType(CUSTOMER)
				.withChannels(copyOf(party.channels())));
		}
		for (final var contactPerson : contactPersons) {
			final var contact = contactPerson.party();
			final var protection = contactPerson.protection();
			rows.add(contactRow(write, customer, engagement)
				.withContactType(CONTACT_PERSON)
				.withPartyId(contact.partyId())
				.withRegistryPartyId(protection.registryPartyId())
				.withFallbackProtection(protection.fallbackProtection())
				.withPartyProtection(contact.protection())
				.withName(contact.name())
				.withRole(contactPerson.role())
				.withAddress(contactAddress(contact.addresses()))
				.withChannels(copyOf(contact.channels())));
			if (protection.registryPartyId() != null) {
				write.contactRegistryPartyIds.add(protection.registryPartyId());
			}
		}
		contactRepository.saveAll(rows);
	}

	private static ContactEntity contactRow(final WriteState write, final CustomerEntity customer, final EngagementEntity engagement) {
		return ContactEntity.create()
			.withCustomer(customer)
			.withEngagement(engagement)
			.withNamespace(engagement.getNamespace())
			.withSource(write.change.source());
	}

	/**
	 * @return a copy of the first postal address, or else the first visiting address, or else the first invoice address,
	 *         or null when the party has none of them
	 */
	private static AddressEmbeddable contactAddress(final List<AddressEmbeddable> addresses) {
		return CONTACT_ADDRESS_TYPES.stream()
			.flatMap(type -> addresses.stream().filter(address -> address.getAddressType() == type).limit(1))
			.findFirst()
			.map(MessageWriter::copyOf)
			.orElse(null);
	}

	private void writeNameAndAddresses(final WriteState write, final CustomerEntity customer, final PartyChange party) {
		final var sourceModified = write.change.sourceModified();
		final var stored = customer.getNameAddressSourceModified();
		if ((party.name() == null && party.addresses().isEmpty()) || (stored != null && stored.isAfter(sourceModified))) {
			return;
		}
		customer.setName(party.name());
		customer.setNameAddressSourceModified(sourceModified);
		if (!write.createdCustomers.containsKey(customer.getId())) {
			customerAddressRepository.deleteAllByCustomerIdExceptTypes(customer.getId(), CITIZEN_TYPES);
		}
		customerAddressRepository.saveAll(party.addresses().stream()
			.map(address -> CustomerAddressEntity.create().withCustomer(customer).withAddress(copyOf(address)))
			.toList());
	}

	private void removeEngagement(final WriteState write, final EngagementEntity engagement) {
		final var customer = engagement.getCustomer();
		engagementRepository.delete(engagement);
		write.customersLosingEngagement.add(customer);
		technicalLogService.log(write.context, customer, ENGAGEMENT_REMOVED);
	}

	/**
	 * Writes Citizen's answers, and gives every person that a new customer, a contact row or an officer points at a row.
	 * The rows are locked in partyId order, after all the customers.
	 */
	private void writePersons(final WriteState write) {
		final var partyIds = new TreeSet<>(write.contactRegistryPartyIds);
		partyIds.addAll(write.prepared.registryAnswers().keySet());
		write.createdCustomers.values().forEach(customerParty -> {
			final var customer = write.customersByPartyId.get(customerParty.party().partyId());
			if (customer.getRegistryPartyId() != null) {
				partyIds.add(customer.getRegistryPartyId());
			}
			profileOf(customerParty).ifPresent(profile -> profile.officers().stream()
				.map(officer -> officer.protection().registryPartyId())
				.filter(Objects::nonNull)
				.forEach(partyIds::add));
		});
		partyIds.forEach(partyId -> protectionService.writePerson(partyId, write.change.municipalityId(), write.prepared.registryAnswers().get(partyId)));
	}

	private void writeProfiles(final WriteState write) {
		write.createdCustomers.values().forEach(customerParty -> profileOf(customerParty)
			.ifPresent(profile -> enterpriseProfileService.write(write.customersByPartyId.get(customerParty.party().partyId()), profile)));
	}

	private static Optional<FetchedProfile> profileOf(final CustomerParty customerParty) {
		return Optional.ofNullable(customerParty.newCustomer()).map(NewCustomer::profile);
	}

	/**
	 * @return the customers that lost their last engagement and have nothing else that keeps them: no note, no contact
	 *         person from REST and no {@code CUSTOMER} data
	 */
	private List<CustomerEntity> deletableCustomers(final WriteState write) {
		return write.customersLosingEngagement.stream()
			.filter(customer -> !engagementRepository.existsByCustomerId(customer.getId()))
			.filter(customer -> !noteRepository.existsByCustomerId(customer.getId()))
			.filter(customer -> !contactRepository.existsByCustomerIdAndSource(customer.getId(), REST))
			.filter(customer -> !sourceObjectRepository.existsByMunicipalityIdAndObjectTypeAndObjectIdAndDeletedFalse(customer.getMunicipalityId(),
				ObjectType.CUSTOMER, customer.getPartyId()))
			.toList();
	}

	/**
	 * Calculates the protection level of every locked customer that is not deleted again. A changed level is logged, and
	 * so is a new customer's first level unless it is {@code NONE}. A customer that the message is not about gets a row
	 * without the object.
	 */
	private void recalculateProtection(final WriteState write, final List<CustomerEntity> deletable) {
		for (final var customer : write.lockedCustomers) {
			if (deletable.contains(customer)) {
				continue;
			}
			final var changed = protectionService.recalculate(customer);
			final var logged = write.createdCustomers.containsKey(customer.getId()) ? customer.getProtectionLevel() != NONE : changed;
			if (logged) {
				final var context = write.objectCustomerIds.contains(customer.getId()) ? write.context : write.context.withoutObject();
				technicalLogService.log(context, customer, PROTECTION_CHANGED);
			}
		}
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
		final var change = write.change;
		final var customerIds = deletable.stream().map(CustomerEntity::getId).toList();
		final var partyIds = deletable.stream().map(CustomerEntity::getPartyId).toList();
		removeContactRows(write, contactRepository.findRowsOfPersons(partyIds, change.municipalityId(), ContactSource.ALL, customerIds, change.objectType(),
			change.objectId(), change.source()));
	}

	/**
	 * Deletes contact rows of deleted persons, and logs {@code CONTACT_REMOVED} once per customer that loses rows and
	 * source of the rows, without the object.
	 */
	private void removeContactRows(final WriteState write, final List<ContactRepository.ContactRow> rows) {
		if (rows.isEmpty()) {
			return;
		}
		final var removed = new TreeMap<String, Map<String, String>>();
		rows.forEach(row -> removed.computeIfAbsent(row.getCustomerId(), id -> new LinkedHashMap<>()).put(row.getSource(), row.getCustomerPartyId()));
		removed.forEach((customerId, sources) -> sources.forEach((source, partyId) -> technicalLogService.log(write.context.forContactRemoved(source),
			customerId, write.change.municipalityId(), partyId, CONTACT_REMOVED, null)));
		contactRepository.deleteAllByIdIn(rows.stream().map(ContactRepository.ContactRow::getId).toList());
	}

	/**
	 * Deletes the customers with one statement, last in the transaction.
	 */
	private void deleteCustomers(final WriteState write, final List<CustomerEntity> deletable) {
		if (deletable.isEmpty()) {
			return;
		}
		deletable.forEach(customer -> technicalLogService.log(write.context, customer, CUSTOMER_DELETED));
		customerRepository.deleteAllByIdIn(deletable.stream().map(CustomerEntity::getId).toList());
	}

	private static AddressEmbeddable copyOf(final AddressEmbeddable address) {
		return AddressEmbeddable.create()
			.withAddressType(address.getAddressType())
			.withCareOf(address.getCareOf())
			.withStreet(address.getStreet())
			.withPostalCode(address.getPostalCode())
			.withCity(address.getCity())
			.withCountry(address.getCountry());
	}

	private static Set<ChannelEmbeddable> copyOf(final List<ChannelEmbeddable> channels) {
		final var copy = new LinkedHashSet<ChannelEmbeddable>();
		channels.forEach(channel -> copy.add(ChannelEmbeddable.create().withType(channel.getType()).withValue(channel.getValue())));
		return copy;
	}

	/**
	 * A customer to lock, by municipality and partyId.
	 */
	private record LockKey(String municipalityId, String partyId) {
	}

	/**
	 * The state of one write of a message.
	 */
	private static final class WriteState {

		private final PreparedMessage prepared;
		private final ObjectChange change;
		private final LogContext context;
		/** The locked customers, in the order they were locked */
		private final List<CustomerEntity> lockedCustomers = new ArrayList<>();
		/** The message's customer parties, by partyId */
		private final Map<String, CustomerEntity> customersByPartyId = new HashMap<>();
		/** The customers that this write created, by id */
		private final Map<String, CustomerParty> createdCustomers = new LinkedHashMap<>();
		/** The ids of the customers that the message is about: its customer parties and those with an engagement */
		private final Set<String> objectCustomerIds = new HashSet<>();
		/** The customers whose engagement in the object is removed */
		private final List<CustomerEntity> customersLosingEngagement = new ArrayList<>();
		/** The persons that the written contact rows point at */
		private final Set<String> contactRegistryPartyIds = new HashSet<>();

		private WriteState(final PreparedMessage prepared, final LogContext context) {
			this.prepared = prepared;
			this.change = prepared.change();
			this.context = context;
		}
	}
}
