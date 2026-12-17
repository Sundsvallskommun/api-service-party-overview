package se.sundsvall.partyoverview.service.protection;

import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.partyoverview.integration.citizen.model.Citizen;
import se.sundsvall.partyoverview.integration.db.ContactRepository;
import se.sundsvall.partyoverview.integration.db.CustomerAddressRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.MissingPerson;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.PersonKey;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.CustomerAddressEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity;
import se.sundsvall.partyoverview.service.TechnicalLogService;
import se.sundsvall.partyoverview.service.enterprise.EnterpriseProfileService;
import se.sundsvall.partyoverview.service.model.LockKey;
import se.sundsvall.partyoverview.service.model.LogContext;
import se.sundsvall.partyoverview.service.util.ColumnValueUtil;

import static java.time.ZoneId.systemDefault;
import static java.util.stream.Collectors.toCollection;
import static org.springframework.transaction.annotation.Propagation.MANDATORY;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.CITIZEN_TYPES;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CITIZEN_ADDRESS_UPDATED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.NAME_ADDRESS_FILLED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.PROFILE_UPDATED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.PROTECTION_CHANGED;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;
import static se.sundsvall.partyoverview.service.util.ColumnValueUtil.fit;

/**
 * Writes what the nightly check found for a batch, in the batch's transaction (§5.4).
 * <p>
 * The methods that write customers lock them with {@code FOR UPDATE} in partyId order, before any person's row in
 * {@code registry_person}, as the message flow does (§3.3), and calculate their levels again. A changed level is logged
 * as {@code PROTECTION_CHANGED}. Every row in the technical log marks the customer for reindexing. A customer that has
 * been deleted since it was selected is skipped and never created again.
 * <p>
 * Every method must be called in a transaction, which {@code DeadlockRetry} runs with READ COMMITTED.
 */
@Component
@Transactional(propagation = MANDATORY)
public class ProtectionRefreshWriter {

	private static final int NAME_MAX_LENGTH = 255;

	private final CustomerRepository customerRepository;
	private final ContactRepository contactRepository;
	private final RegistryPersonRepository registryPersonRepository;
	private final CustomerAddressRepository customerAddressRepository;
	private final ProtectionService protectionService;
	private final EnterpriseProfileService enterpriseProfileService;
	private final TechnicalLogService technicalLogService;
	private final EntityManager entityManager;

	public ProtectionRefreshWriter(final CustomerRepository customerRepository, final ContactRepository contactRepository,
		final RegistryPersonRepository registryPersonRepository, final CustomerAddressRepository customerAddressRepository,
		final ProtectionService protectionService, final EnterpriseProfileService enterpriseProfileService, final TechnicalLogService technicalLogService,
		final EntityManager entityManager) {
		this.customerRepository = customerRepository;
		this.contactRepository = contactRepository;
		this.registryPersonRepository = registryPersonRepository;
		this.customerAddressRepository = customerAddressRepository;
		this.protectionService = protectionService;
		this.enterpriseProfileService = enterpriseProfileService;
		this.technicalLogService = technicalLogService;
		this.entityManager = entityManager;
	}

	/**
	 * Writes what LegalEntity answered for company customers:
	 * <ul>
	 * <li>A company that LegalEntity does not know gets {@code legal_entity_not_found_checked}, and nothing else changes.
	 * An answer with the company sets it to null.</li>
	 * <li>A customer that still has {@code registry_party_unknown} gets the ownership that was looked up again. A sole
	 * trader's owner gets a row in {@code registry_person} with {@code UNKNOWN} when it has none.</li>
	 * <li>A customer whose {@code name_address_source_modified} is null gets the company's name and addresses, logged as
	 * {@code NAME_ADDRESS_FILLED}.</li>
	 * <li>A profile is written, and logged as {@code PROFILE_UPDATED} unless only {@code fetched} moved. The officers'
	 * persons get rows with {@code UNKNOWN} when they have none.</li>
	 * </ul>
	 *
	 * @param  context the context of the nightly check
	 * @param  answers the answers, at most one per customer
	 * @return         the number of customers that were written, by whether LegalEntity knew the company
	 */
	public WrittenCompanies writeCompanies(final LogContext context, final Collection<CompanyAnswer> answers) {
		final var answersByKey = new TreeMap<LockKey, CompanyAnswer>();
		answers.forEach(answer -> answersByKey.put(answer.key(), answer));
		final var locked = lock(answersByKey.keySet());

		final var persons = new TreeMap<String, String>();
		var notFound = 0;
		for (final var entry : locked.entrySet()) {
			final var answer = answersByKey.get(entry.getKey());
			writeCompany(context, entry.getValue(), answer, persons);
			if (answer.isNotFound()) {
				notFound++;
			}
		}
		persons.forEach((partyId, municipalityId) -> protectionService.writePerson(partyId, municipalityId, null));
		entityManager.flush();
		recalculate(context, locked.values());
		return new WrittenCompanies(locked.size() - notFound, notFound);
	}

	/**
	 * Writes Citizen's answers in the persons' rows in {@code registry_person}, with the ordering guard, after locking
	 * every customer that points at the persons. Every one of those customers gets its level calculated again, also when
	 * an answer does not change the person's row. A private customer whose person's row took the answer also gets:
	 * <ul>
	 * <li>the name and the address from Citizen, when its {@code name_address_source_modified} is null, logged as
	 * {@code NAME_ADDRESS_FILLED}, with {@code name_address_source_modified} set to the current time</li>
	 * <li>otherwise Citizen's address, when it differs from the customer's address from Citizen, logged as
	 * {@code CITIZEN_ADDRESS_UPDATED}. A person without an address removes the customer's. The name, the addresses from
	 * the sources and {@code name_address_source_modified} are left as they are.</li>
	 * </ul>
	 * A person that Citizen has no record for changes no name or address. A sole trader never gets its owner's name or
	 * address.
	 *
	 * @param  context the context of the change
	 * @param  answers the answers, at most one per person
	 * @return         the number of persons whose row took the answer
	 */
	public int writePersons(final LogContext context, final Collection<PersonAnswer> answers) {
		final var answersByPartyId = new TreeMap<String, PersonAnswer>();
		answers.forEach(answer -> answersByPartyId.put(answer.partyId(), answer));
		final var locked = lock(keysPointingAt(answersByPartyId.keySet()));

		final var written = new HashSet<String>();
		for (final var answer : answersByPartyId.values()) {
			if (protectionService.writePerson(answer.partyId(), answer.municipalityId(), answer.answer())) {
				written.add(answer.partyId());
			}
		}
		entityManager.flush();
		recalculate(context, locked.values());

		for (final var customer : locked.values()) {
			final var answer = written.contains(customer.getRegistryPartyId()) ? answersByPartyId.get(customer.getRegistryPartyId()) : null;
			if (customer.getPartyType() == PRIVATE && answer != null && answer.citizen() != null) {
				writeNameAndAddress(context, customer, answer.citizen());
			}
		}
		return written.size();
	}

	/**
	 * Deletes the rows in {@code registry_person} of persons that neither a customer nor a contact row points at. The
	 * customers and then the contact rows that point at the persons are locked first, in the order of their index on
	 * {@code registry_party_id}, also those that another transaction is writing, which are waited for. The rows of the
	 * persons that nothing points at are then locked in partyId order, as the message flow locks them, so that the
	 * deletion, which checks the references again, does not wait for any of them.
	 *
	 * @param  persons the persons' rows, read as unreferenced without locking them
	 * @return         the number of rows deleted
	 */
	public int deleteUnreferencedPersons(final Collection<PersonKey> persons) {
		final var partyIds = persons.stream().map(PersonKey::getPartyId).collect(toCollection(TreeSet::new));
		final var referenced = new HashSet<String>();
		customerRepository.findForUpdateByRegistryPartyIdIn(partyIds).forEach(customer -> referenced.add(customer.getRegistryPartyId()));
		contactRepository.findForUpdateByRegistryPartyIdIn(partyIds).forEach(contact -> referenced.add(contact.getRegistryPartyId()));
		final var ids = new ArrayList<String>();
		partyIds.stream()
			.filter(partyId -> !referenced.contains(partyId))
			.forEach(partyId -> registryPersonRepository.findForUpdateByPartyId(partyId).ifPresent(person -> ids.add(person.getId())));
		return ids.isEmpty() ? 0 : registryPersonRepository.deleteUnreferencedByIdIn(ids);
	}

	/**
	 * Creates the rows in {@code registry_person} with {@code UNKNOWN} for persons that customers or contact rows point at
	 * but that have none, after locking the customers that point at them, whose levels are calculated again.
	 *
	 * @param  context the context of the nightly check
	 * @param  persons the persons, each with a municipality to create the row with
	 * @return         the number of rows created, which leaves out a row that another transaction has created since the
	 *                 persons were read
	 */
	public int recreatePersons(final LogContext context, final Collection<MissingPerson> persons) {
		final var municipalities = new TreeMap<String, String>();
		persons.forEach(person -> municipalities.putIfAbsent(person.getPartyId(), person.getMunicipalityId()));
		final var locked = lock(keysPointingAt(municipalities.keySet()));

		var created = 0;
		for (final var person : municipalities.entrySet()) {
			if (protectionService.writePerson(person.getKey(), person.getValue(), null)) {
				created++;
			}
		}
		entityManager.flush();
		recalculate(context, locked.values());
		return created;
	}

	private void writeCompany(final LogContext context, final CustomerEntity customer, final CompanyAnswer answer, final Map<String, String> persons) {
		if (answer.isNotFound()) {
			customer.setLegalEntityNotFoundChecked(answer.called());
			return;
		}
		customer.setLegalEntityNotFoundChecked(null);

		final var ownership = answer.ownership();
		if (ownership != null && customer.isRegistryPartyUnknown()) {
			customer.setRegistryPartyId(ownership.registryPartyId());
			customer.setRegistryPartyUnknown(ownership.registryPartyUnknown());
			if (ownership.registryPartyId() != null) {
				persons.putIfAbsent(ownership.registryPartyId(), customer.getMunicipalityId());
			}
		}

		if (customer.getNameAddressSourceModified() == null) {
			writeCompanyNameAndAddresses(context, customer, answer.legalEntity());
		}

		if (answer.profile() != null && enterpriseProfileService.write(customer, answer.profile())) {
			technicalLogService.log(context, customer, PROFILE_UPDATED);
			answer.profile().officers().stream()
				.map(officer -> officer.protection().registryPartyId())
				.filter(Objects::nonNull)
				.forEach(partyId -> persons.putIfAbsent(partyId, customer.getMunicipalityId()));
		}
	}

	/**
	 * Gives a company the name and addresses from LegalEntity, which replace any addresses from the sources. Nothing is
	 * written when LegalEntity has neither.
	 */
	private void writeCompanyNameAndAddresses(final LogContext context, final CustomerEntity customer, final LegalEntity legalEntity) {
		final var addresses = fitted(legalEntity.addresses());
		if (legalEntity.name() == null && addresses.isEmpty()) {
			return;
		}
		customer.setName(fit(legalEntity.name(), NAME_MAX_LENGTH));
		customer.setNameAddressSourceModified(OffsetDateTime.now(systemDefault()));
		customerAddressRepository.deleteAllByCustomerIdExceptTypes(customer.getId(), CITIZEN_TYPES);
		saveAddresses(customer, addresses);
		technicalLogService.log(context, customer, NAME_ADDRESS_FILLED);
	}

	private void writeNameAndAddress(final LogContext context, final CustomerEntity customer, final Citizen citizen) {
		final var addresses = fitted(citizen.addresses());
		if (customer.getNameAddressSourceModified() == null) {
			if (citizen.name() == null && addresses.isEmpty()) {
				return;
			}
			customer.setName(fit(citizen.name(), NAME_MAX_LENGTH));
			customer.setNameAddressSourceModified(OffsetDateTime.now(systemDefault()));
			replaceCitizenAddresses(customer, addresses);
			technicalLogService.log(context, customer, NAME_ADDRESS_FILLED);
			return;
		}
		final var stored = customerAddressRepository.findByCustomerIdOrderByAddressStreetAscIdAsc(customer.getId()).stream()
			.map(CustomerAddressEntity::getAddress)
			.filter(address -> CITIZEN_TYPES.contains(address.getAddressType()))
			.toList();
		if (stored.size() != addresses.size() || !new HashSet<>(stored).equals(new HashSet<>(addresses))) {
			replaceCitizenAddresses(customer, addresses);
			technicalLogService.log(context, customer, CITIZEN_ADDRESS_UPDATED);
		}
	}

	private void replaceCitizenAddresses(final CustomerEntity customer, final List<AddressEmbeddable> addresses) {
		customerAddressRepository.deleteAllByCustomerIdAndTypes(customer.getId(), CITIZEN_TYPES);
		saveAddresses(customer, addresses);
	}

	private void saveAddresses(final CustomerEntity customer, final List<AddressEmbeddable> addresses) {
		customerAddressRepository.saveAll(addresses.stream()
			.map(address -> CustomerAddressEntity.create().withCustomer(customer).withAddress(address))
			.toList());
	}

	/**
	 * The addresses as they are stored, so that they compare equal to the stored ones when nothing has changed.
	 */
	private static List<AddressEmbeddable> fitted(final List<AddressEmbeddable> addresses) {
		return addresses.stream().map(ColumnValueUtil::fitAddress).distinct().toList();
	}

	private Collection<LockKey> keysPointingAt(final Collection<String> registryPartyIds) {
		if (registryPartyIds.isEmpty()) {
			return List.of();
		}
		return customerRepository.findKeysByRegistryPartyIdIn(registryPartyIds).stream()
			.map(key -> new LockKey(key.getMunicipalityId(), key.getPartyId()))
			.toList();
	}

	/**
	 * Locks the customers in partyId order.
	 *
	 * @return the customers that exist, by key, in the order they were locked
	 */
	private Map<LockKey, CustomerEntity> lock(final Collection<LockKey> keys) {
		final var locked = new LinkedHashMap<LockKey, CustomerEntity>();
		new TreeSet<>(keys).forEach(key -> customerRepository.findForUpdateByMunicipalityIdAndPartyId(key.municipalityId(), key.partyId())
			.ifPresent(customer -> locked.put(key, customer)));
		return locked;
	}

	private void recalculate(final LogContext context, final Collection<CustomerEntity> customers) {
		for (final var customer : customers) {
			if (protectionService.recalculate(customer)) {
				technicalLogService.log(context, customer, PROTECTION_CHANGED);
			}
		}
	}

	/**
	 * The company customers that {@link #writeCompanies} wrote.
	 *
	 * @param found    the customers that got LegalEntity's answer with the company
	 * @param notFound the customers that got {@code legal_entity_not_found_checked}
	 */
	public record WrittenCompanies(int found, int notFound) {
	}
}
