package se.sundsvall.partyoverview.service.message;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;
import java.util.function.Function;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.db.CustomerAddressRepository;
import se.sundsvall.partyoverview.integration.db.EngagementRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerAddressEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.service.customer.CustomerCreator;
import se.sundsvall.partyoverview.service.customer.CustomerLocker;
import se.sundsvall.partyoverview.service.customer.ProtectionService;
import se.sundsvall.partyoverview.service.enterprise.EnterpriseProfileService;
import se.sundsvall.partyoverview.service.message.PreparedMessage.CustomerParty;
import se.sundsvall.partyoverview.service.model.FetchedProfile;
import se.sundsvall.partyoverview.service.model.LockKey;
import se.sundsvall.partyoverview.service.model.NewCustomer;
import se.sundsvall.partyoverview.service.model.ObjectChange;
import se.sundsvall.partyoverview.service.model.PartyChange;
import se.sundsvall.partyoverview.service.technicallog.TechnicalLogWriter;

import static java.util.stream.Collectors.toMap;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.CITIZEN_TYPES;
import static se.sundsvall.partyoverview.integration.db.model.ContactType.CUSTOMER;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.PROTECTION_CHANGED;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.service.util.EmbeddableCopyUtil.copyOf;

/**
 * Locks and creates the customers that a message concerns, and writes their names, addresses, persons, profiles and
 * protection levels. Is called in the transaction of {@link MessageWriter}.
 */
@Component
class MessageCustomers {

	private final EngagementRepository engagementRepository;
	private final CustomerAddressRepository customerAddressRepository;
	private final CustomerLocker customerLocker;
	private final CustomerCreator customerCreator;
	private final ProtectionService protectionService;
	private final EnterpriseProfileService enterpriseProfileService;
	private final TechnicalLogWriter technicalLogWriter;

	MessageCustomers(final EngagementRepository engagementRepository, final CustomerAddressRepository customerAddressRepository, final CustomerLocker customerLocker,
		final CustomerCreator customerCreator, final ProtectionService protectionService, final EnterpriseProfileService enterpriseProfileService,
		final TechnicalLogWriter technicalLogWriter) {
		this.engagementRepository = engagementRepository;
		this.customerAddressRepository = customerAddressRepository;
		this.customerLocker = customerLocker;
		this.customerCreator = customerCreator;
		this.protectionService = protectionService;
		this.enterpriseProfileService = enterpriseProfileService;
		this.technicalLogWriter = technicalLogWriter;
	}

	/**
	 * Locks every customer that the message concerns: its customer parties, which are created when they are missing, and,
	 * only when they exist, the customers with an engagement in the object, the contact persons that are customers and
	 * the customers that point at a person that Citizen answered for.
	 */
	void lock(final WriteState write) {
		final var municipalityId = write.change().municipalityId();
		final var customerParties = write.prepared().customers().stream()
			.collect(toMap(customerParty -> new LockKey(municipalityId, customerParty.party().partyId()), Function.identity()));

		final var keys = new HashSet<>(customerParties.keySet());
		keys.addAll(keysWithEngagement(write.change()));
		write.prepared().contactPersons().stream()
			.map(contact -> contact.party().partyId())
			.filter(Objects::nonNull)
			.forEach(partyId -> keys.add(new LockKey(municipalityId, partyId)));
		keys.addAll(customerLocker.keysPointingAt(write.prepared().registryAnswers().keySet()));

		final var locked = customerLocker.lock(keys, key -> Optional.ofNullable(customerParties.get(key)).map(customerParty -> create(write, key, customerParty)));
		write.locked(locked.values());
		customerParties.forEach((key, customerParty) -> write.party(customerParty, locked.get(key)));
	}

	/**
	 * @return the customers with an engagement in the message's object, and none for {@code CUSTOMER}, which has no
	 *         engagements
	 */
	List<LockKey> keysWithEngagement(final ObjectChange change) {
		if (change.objectType() == ObjectType.CUSTOMER) {
			return List.of();
		}
		return engagementRepository
			.findCustomersByMunicipalityIdAndObjectTypeAndObjectIdAndSource(change.municipalityId(), change.objectType(), change.objectId(), change.source()).stream()
			.map(engagement -> new LockKey(change.municipalityId(), engagement.getCustomerPartyId()))
			.toList();
	}

	private CustomerEntity create(final WriteState write, final LockKey key, final CustomerParty customerParty) {
		final var customer = customerCreator.create(key, customerParty.party().partyType(), customerParty.newCustomer(), write.context());
		write.created(customer, customerParty);
		return customer;
	}

	/**
	 * Gives the customer the party's name and addresses, which replace those from the sources, unless the party has
	 * neither or the customer's come from a later change.
	 */
	void writeNameAndAddresses(final WriteState write, final CustomerEntity customer, final PartyChange party) {
		final var sourceModified = write.change().sourceModified();
		final var stored = customer.getNameAddressSourceModified();
		if ((party.name() == null && party.addresses().isEmpty()) || (stored != null && stored.isAfter(sourceModified))) {
			return;
		}
		customer.setName(party.name());
		customer.setNameAddressSourceModified(sourceModified);
		if (!write.isCreated(customer)) {
			customerAddressRepository.deleteAllByCustomerIdExceptTypes(customer.getId(), CITIZEN_TYPES);
		}
		customerAddressRepository.saveAll(party.addresses().stream()
			.map(address -> CustomerAddressEntity.create().withCustomer(customer).withAddress(copyOf(address)))
			.toList());
	}

	/**
	 * Writes Citizen's answers, and gives every person that a new customer, a contact row or an officer points at a row.
	 * The rows are locked in partyId order, after all the customers.
	 */
	void writePersons(final WriteState write) {
		final var registryAnswers = write.prepared().registryAnswers();
		final var partyIds = new TreeSet<>(write.contactRegistryPartyIds());
		partyIds.addAll(registryAnswers.keySet());
		write.createdParties().forEach(customerParty -> {
			Optional.ofNullable(write.customerOf(customerParty).getRegistryPartyId()).ifPresent(partyIds::add);
			profileOf(customerParty).map(FetchedProfile::officerRegistryPartyIds).ifPresent(partyIds::addAll);
		});
		partyIds.forEach(partyId -> protectionService.writePerson(partyId, write.change().municipalityId(), registryAnswers.get(partyId)));
	}

	/**
	 * Gives the companies that the write created their profiles.
	 */
	void writeProfiles(final WriteState write) {
		write.createdParties().forEach(customerParty -> profileOf(customerParty)
			.ifPresent(profile -> enterpriseProfileService.write(write.customerOf(customerParty), profile)));
	}

	private static Optional<FetchedProfile> profileOf(final CustomerParty customerParty) {
		return Optional.ofNullable(customerParty.newCustomer()).map(NewCustomer::profile);
	}

	/**
	 * Calculates the protection level of every locked customer that is not to be deleted again. A changed level is
	 * logged, and so is a new customer's first level unless it is {@code NONE}. A customer that the message is not about
	 * gets a row without the object.
	 *
	 * @param write     the write of the message
	 * @param deletable the customers that are to be deleted
	 */
	void recalculateProtection(final WriteState write, final List<CustomerEntity> deletable) {
		for (final var customer : write.lockedCustomers()) {
			if (deletable.contains(customer)) {
				continue;
			}
			final var changed = protectionService.recalculate(customer);
			if (write.isCreated(customer) ? customer.getProtectionLevel() != NONE : changed) {
				technicalLogWriter.log(write.contextOf(customer), customer, PROTECTION_CHANGED);
			}
		}
	}
}
