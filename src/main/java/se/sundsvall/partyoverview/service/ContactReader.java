package se.sundsvall.partyoverview.service;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Order;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.db.ContactRepository;
import se.sundsvall.partyoverview.integration.db.ContactRepository.ContactPersonProtection;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository.CustomerLevel;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.model.ContactEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.integration.db.model.RegistryPersonEntity;
import se.sundsvall.partyoverview.service.model.ContactLevel;
import se.sundsvall.partyoverview.service.model.Contacts;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toSet;
import static se.sundsvall.partyoverview.integration.db.model.ContactType.CONTACT_PERSON;
import static se.sundsvall.partyoverview.integration.db.model.ContactType.CUSTOMER;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.PROTECTED_REGISTRATION;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNVERIFIED;
import static se.sundsvall.partyoverview.service.mapper.ContactMapper.toContactChannels;
import static se.sundsvall.partyoverview.service.mapper.ContactMapper.toContactPerson;

/**
 * Reads contact rows, the customer's own and those of its engagements, and works out the contact persons' protection
 * levels when they are read. The level is never stored on a row, so a new level in {@code registry_person} shows at
 * once on all the person's rows in all municipalities.
 * <p>
 * A contact person's level is the highest of the source's {@code party_protection} and:
 * <ul>
 * <li>the level of the customer with the row's {@code party_id} in the row's municipality, if there is one</li>
 * <li>the level in the person's row in {@code registry_person}, if the row has a {@code registry_party_id}, and
 * {@code UNKNOWN} when the person's row is missing</li>
 * <li>the row's {@code fallback_protection}, but only when neither of the two above exists</li>
 * </ul>
 * Citizen's values always come from the person's row in {@code registry_person}. Whatever the number of rows, the
 * levels are read with two queries: one for the customers and one for the persons.
 * <p>
 * Must be called in a transaction.
 */
@Component
public class ContactReader {

	private static final Sort CONTACT_ORDER = Sort.by(Order.asc("name").nullsLast(), Order.asc("id"));
	/** The levels of a contact person that a search hit shows as protected. */
	private static final Set<ProtectionLevel> PROTECTED = EnumSet.of(UNKNOWN, SECRECY_MARKING, PROTECTED_REGISTRATION);

	private final ContactRepository contactRepository;
	private final CustomerRepository customerRepository;
	private final RegistryPersonRepository registryPersonRepository;

	public ContactReader(final ContactRepository contactRepository, final CustomerRepository customerRepository, final RegistryPersonRepository registryPersonRepository) {
		this.contactRepository = contactRepository;
		this.customerRepository = customerRepository;
		this.registryPersonRepository = registryPersonRepository;
	}

	/**
	 * Reads the customer's own contact details: the channels from {@code CUSTOMER} messages and the contact persons
	 * without an engagement, such as a company's officers. Nothing from the customer's engagements is read.
	 *
	 * @param  customer   the customer
	 * @param  namespaces the namespaces whose rows are read besides the global ones, or empty for all rows
	 * @return            the customer's channels and contact persons
	 */
	public Contacts readOwn(final CustomerEntity customer, final Collection<String> namespaces) {
		final var rows = namespaces.isEmpty()
			? contactRepository.findByCustomerIdAndEngagementIsNull(customer.getId(), CONTACT_ORDER)
			: contactRepository.findByCustomerIdAndEngagementIsNullAndNamespaceInOrCustomerIdAndEngagementIsNullAndNamespaceIsNull(customer.getId(), namespaces, customer.getId(),
				CONTACT_ORDER);
		return toContacts(rows, levelsOf(customer.getMunicipalityId(), rows));
	}

	/**
	 * Reads the contact details of engagements with one query for the rows: each engagement's channels of the customer and
	 * its contact persons.
	 *
	 * @param  municipalityId the municipality of the engagements
	 * @param  engagementIds  the engagements' ids
	 * @return                the contact details of each engagement that has any, by the engagement's id
	 */
	public Map<String, Contacts> readOfEngagements(final String municipalityId, final Collection<String> engagementIds) {
		if (engagementIds.isEmpty()) {
			return Map.of();
		}
		final var rows = contactRepository.findByEngagementIdIn(engagementIds, CONTACT_ORDER);
		final var levels = levelsOf(municipalityId, rows);
		return rows.stream()
			.collect(groupingBy(row -> row.getEngagement().getId()))
			.entrySet().stream()
			.collect(toMap(Map.Entry::getKey, entry -> toContacts(entry.getValue(), levels)));
	}

	/**
	 * Finds the customers that have a contact person whose level is {@code UNKNOWN} or higher, worked out as described on
	 * the class, among the contact persons of the customers themselves and of their engagements. {@code UNVERIFIED} does
	 * not count. Whatever the number of customers, the levels are read with one query.
	 *
	 * @param  municipalityId the customers' municipality
	 * @param  customerIds    the customers' ids
	 * @param  namespaces     the namespaces whose contact persons count besides the global ones, or empty for all
	 * @return                the ids of the customers that have such a contact person
	 */
	public Set<String> findCustomersWithProtectedContacts(final String municipalityId, final Collection<String> customerIds, final Collection<String> namespaces) {
		if (customerIds.isEmpty()) {
			return Set.of();
		}
		final var rows = namespaces.isEmpty()
			? contactRepository.findContactPersonProtection(municipalityId, customerIds, PROTECTED)
			: contactRepository.findContactPersonProtectionInNamespaces(municipalityId, customerIds, namespaces, PROTECTED);
		return rows.stream()
			.filter(row -> PROTECTED.contains(level(row.getPartyProtection(), row.getCustomerLevel(), registryLevel(row.getRegistryPartyId(), row.getPersonPartyId() != null,
				row.getPersonLevel()), row.getFallbackProtection())))
			.map(ContactPersonProtection::getCustomerId)
			.collect(toSet());
	}

	/**
	 * Works out a contact person's level, as described on the class.
	 *
	 * @param  partyProtection    the protection that the source states for the contact person, or null
	 * @param  customerLevel      the level of the customer with the contact person's partyId in the row's municipality, or
	 *                            null when there is no such customer
	 * @param  registryLevel      the level in the person's row in {@code registry_person}, {@code UNKNOWN} when that row is
	 *                            missing, or null when the contact row has no {@code registry_party_id}
	 * @param  fallbackProtection the contact row's fixed level, or null
	 * @return                    the level, or {@code UNVERIFIED} when nothing is known about the protection
	 */
	private static ProtectionLevel level(final ProtectionLevel partyProtection, final ProtectionLevel customerLevel, final ProtectionLevel registryLevel,
		final ProtectionLevel fallbackProtection) {
		final var fallback = customerLevel == null && registryLevel == null ? fallbackProtection : null;
		return ProtectionLevel.highest(partyProtection, customerLevel, registryLevel, fallback).orElse(UNVERIFIED);
	}

	private Map<String, ContactLevel> levelsOf(final String municipalityId, final List<ContactEntity> rows) {
		final var contactPersons = rows.stream()
			.filter(row -> row.getContactType() == CONTACT_PERSON)
			.toList();
		final var customerLevels = customerLevelsOf(municipalityId, contactPersons);
		final var persons = personsOf(contactPersons);
		return contactPersons.stream()
			.collect(toMap(ContactEntity::getId, row -> levelOf(row, customerLevels, persons)));
	}

	private Map<String, ProtectionLevel> customerLevelsOf(final String municipalityId, final List<ContactEntity> contactPersons) {
		final var partyIds = contactPersons.stream()
			.map(ContactEntity::getPartyId)
			.filter(Objects::nonNull)
			.collect(toSet());
		if (partyIds.isEmpty()) {
			return Map.of();
		}
		return customerRepository.findLevelsByMunicipalityIdAndPartyIdIn(municipalityId, partyIds).stream()
			.collect(toMap(CustomerLevel::getPartyId, CustomerLevel::getProtectionLevel));
	}

	private Map<String, RegistryPersonEntity> personsOf(final List<ContactEntity> contactPersons) {
		final var registryPartyIds = contactPersons.stream()
			.map(ContactEntity::getRegistryPartyId)
			.filter(Objects::nonNull)
			.collect(toSet());
		if (registryPartyIds.isEmpty()) {
			return Map.of();
		}
		return registryPersonRepository.findByPartyIdIn(registryPartyIds).stream()
			.collect(toMap(RegistryPersonEntity::getPartyId, Function.identity()));
	}

	/**
	 * @param  registryPartyId the contact row's {@code registry_party_id}, or null
	 * @param  personFound     whether the person has a row in {@code registry_person}
	 * @param  personLevel     the level in the person's row, if it has one
	 * @return                 the level that the person's row gives: null without a {@code registry_party_id}, and
	 *                         {@code UNKNOWN} when the row is missing
	 */
	private static ProtectionLevel registryLevel(final String registryPartyId, final boolean personFound, final ProtectionLevel personLevel) {
		if (registryPartyId == null) {
			return null;
		}
		return personFound ? personLevel : UNKNOWN;
	}

	private static ContactLevel levelOf(final ContactEntity row, final Map<String, ProtectionLevel> customerLevels, final Map<String, RegistryPersonEntity> persons) {
		final var customerLevel = row.getPartyId() == null ? null : customerLevels.get(row.getPartyId());
		final var person = row.getRegistryPartyId() == null ? null : persons.get(row.getRegistryPartyId());
		final var registryLevel = registryLevel(row.getRegistryPartyId(), person != null, person == null ? null : person.getProtection());
		return new ContactLevel(level(row.getPartyProtection(), customerLevel, registryLevel, row.getFallbackProtection()),
			person == null ? null : person.getClassified(),
			person == null ? null : person.getProtectedNr());
	}

	private static Contacts toContacts(final List<ContactEntity> rows, final Map<String, ContactLevel> levels) {
		final var channels = toContactChannels(rows.stream()
			.filter(row -> row.getContactType() == CUSTOMER)
			.toList());
		final var contactPersons = rows.stream()
			.filter(row -> row.getContactType() == CONTACT_PERSON)
			.map(row -> toContactPerson(row, levels.get(row.getId())))
			.toList();
		return new Contacts(channels, contactPersons);
	}
}
