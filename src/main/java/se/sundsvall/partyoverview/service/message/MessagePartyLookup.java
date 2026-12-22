package se.sundsvall.partyoverview.service.message;

import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.service.message.PartyClassifier.ClassifiedParties;
import se.sundsvall.partyoverview.service.message.PartyClassifier.ContactCandidate;
import se.sundsvall.partyoverview.service.message.PreparedMessage.ContactPerson;
import se.sundsvall.partyoverview.service.message.PreparedMessage.CustomerParty;
import se.sundsvall.partyoverview.service.model.ContactProtection;
import se.sundsvall.partyoverview.service.model.FetchedProfile;
import se.sundsvall.partyoverview.service.model.NewCustomer;
import se.sundsvall.partyoverview.service.model.ObjectChange;
import se.sundsvall.partyoverview.service.model.PartyChange;
import se.sundsvall.partyoverview.service.party.PartyLookup;

import static java.time.ZoneId.systemDefault;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.ENTERPRISE;

/**
 * Looks up what is needed to create a message's new customers and to check its contact persons' protection, and the
 * population register's status of the persons they point at. Is not to be called in a transaction.
 * <ul>
 * <li>A new company customer, and a company contact person that is not a customer, is checked for being a sole trader,
 * whose owner's protection is fetched from the population register. A new company customer also gets its profile and
 * officers from LegalEntity. {@link PartyLookup} makes these lookups.</li>
 * <li>The population register's status is fetched for every person that a new customer, a contact person or an officer
 * points at, and that is missing in {@code registry_person} or has {@code UNKNOWN}.</li>
 * </ul>
 * When Citizen or LegalEntity does not answer, the message is still prepared, with an unknown or unverified protection,
 * or without a profile, and one WARN per integration gives the message's source and the number of customers and contact
 * persons concerned. A 401 from Citizen, and every other {@code ClientProblem}, is thrown.
 */
@Component
class MessagePartyLookup {

	private static final Logger LOG = LoggerFactory.getLogger(MessagePartyLookup.class);

	private final CustomerRepository customerRepository;
	private final PartyLookup partyLookup;

	MessagePartyLookup(final CustomerRepository customerRepository, final PartyLookup partyLookup) {
		this.customerRepository = customerRepository;
		this.partyLookup = partyLookup;
	}

	/**
	 * @param  change     the message's change
	 * @param  classified the message's parties, each with a partyId unless it is a contact person without one
	 * @return            the message, ready to be written
	 */
	PreparedMessage prepare(final ObjectChange change, final ClassifiedParties classified) {
		final var municipalityId = change.municipalityId();
		final var noAnswers = new NoAnswers();
		final var existing = existingCustomers(municipalityId, classified);
		final var customers = classified.customers().stream()
			.map(party -> new CustomerParty(party, existing.containsKey(party.partyId()) ? null : newCustomer(municipalityId, party, noAnswers)))
			.toList();
		final var contactPersons = classified.contactPersons().stream()
			.map(contact -> new ContactPerson(contact.party(), contact.role(), contactProtection(municipalityId, contact.party(), existing, noAnswers::contactPerson)))
			.toList();
		final var registryAnswers = partyLookup.registryAnswers(municipalityId, registryPartyIds(customers, contactPersons),
			(integration, unanswered) -> noAnswers.persons(integration, unanswered, customers, contactPersons));
		noAnswers.log(change.source());
		return new PreparedMessage(change, customers, contactPersons, classified.retainablePartyIds(), registryAnswers);
	}

	/**
	 * @return the parties that are customers, by partyId
	 */
	private Map<String, CustomerEntity> existingCustomers(final String municipalityId, final ClassifiedParties classified) {
		final var partyIds = Stream.concat(classified.customers().stream(), classified.contactPersons().stream().map(ContactCandidate::party))
			.map(PartyChange::partyId)
			.filter(Objects::nonNull)
			.collect(Collectors.toSet());
		return partyIds.isEmpty() ? Map.of()
			: customerRepository.findByMunicipalityIdAndPartyIdIn(municipalityId, partyIds).stream()
				.collect(Collectors.toMap(CustomerEntity::getPartyId, Function.identity()));
	}

	/**
	 * @return the persons that the new customers, their officers and the contact persons point at
	 */
	private static Set<String> registryPartyIds(final List<CustomerParty> customers, final List<ContactPerson> contactPersons) {
		final var partyIds = new LinkedHashSet<String>();
		customers.stream().map(CustomerParty::newCustomer).filter(Objects::nonNull).forEach(newCustomer -> {
			Optional.ofNullable(newCustomer.registryPartyId()).ifPresent(partyIds::add);
			Optional.ofNullable(newCustomer.profile()).map(FetchedProfile::officerRegistryPartyIds).ifPresent(partyIds::addAll);
		});
		contactPersons.stream().map(contact -> contact.protection().registryPartyId()).filter(Objects::nonNull).forEach(partyIds::add);
		return partyIds;
	}

	private NewCustomer newCustomer(final String municipalityId, final PartyChange party, final NoAnswers noAnswers) {
		if (party.partyType() != ENTERPRISE) {
			return new NewCustomer(party.partyId(), false, null);
		}
		final var fetched = OffsetDateTime.now(systemDefault());
		final var legalEntity = partyLookup.legalEntity(municipalityId, party.partyId(), noAnswers::customer);
		return partyLookup.newEnterprise(municipalityId, party.legalId(), legalEntity, fetched, noAnswers::customer, noAnswers::contactPerson);
	}

	private ContactProtection contactProtection(final String municipalityId, final PartyChange party, final Map<String, CustomerEntity> existing,
		final Consumer<String> onNoAnswer) {
		if (party.partyId() == null) {
			return ContactProtection.unverified();
		}
		if (party.partyType() != ENTERPRISE) {
			return ContactProtection.registry(party.partyId());
		}
		final var customer = existing.get(party.partyId());
		if (customer != null && !customer.isRegistryPartyUnknown()) {
			return customer.getRegistryPartyId() != null ? ContactProtection.registry(customer.getRegistryPartyId()) : ContactProtection.company();
		}
		return partyLookup.enterpriseProtection(municipalityId, party.partyId(), party.legalId(), onNoAnswer);
	}

	/**
	 * Counts, per integration, the customers and contact persons of a message that get an unknown or unverified
	 * protection, or no profile, because Citizen or LegalEntity did not answer.
	 */
	private static final class NoAnswers {

		private final Map<String, Concerned> concerned = new TreeMap<>();

		void customer(final String integration) {
			add(integration, 1, 0);
		}

		void contactPerson(final String integration) {
			add(integration, 0, 1);
		}

		/**
		 * Counts the new customers, the contact persons and the new companies' officers that point at a person whose status
		 * the integration did not answer for.
		 */
		void persons(final String integration, final Set<String> partyIds, final List<CustomerParty> customers, final List<ContactPerson> contactPersons) {
			final var newCustomers = customers.stream().map(CustomerParty::newCustomer).filter(Objects::nonNull).toList();
			final var officers = newCustomers.stream()
				.map(NewCustomer::profile)
				.filter(Objects::nonNull)
				.flatMap(profile -> profile.officerRegistryPartyIds().stream())
				.filter(partyIds::contains)
				.count();
			add(integration,
				newCustomers.stream().filter(newCustomer -> partyIds.contains(newCustomer.registryPartyId())).count(),
				contactPersons.stream().filter(contactPerson -> partyIds.contains(contactPerson.protection().registryPartyId())).count() + officers);
		}

		private void add(final String integration, final long customers, final long contactPersons) {
			concerned.merge(integration, new Concerned(customers, contactPersons), Concerned::plus);
		}

		/**
		 * Logs one WARN per integration that did not answer, with the message's source and the numbers, and without
		 * partyIds.
		 */
		void log(final String source) {
			concerned.forEach((integration, count) -> LOG.warn("{} did not answer in a message from {}. Customers concerned: {}, contact persons concerned: {}",
				integration, source, count.customers(), count.contactPersons()));
		}

		private record Concerned(long customers, long contactPersons) {

			Concerned plus(final Concerned other) {
				return new Concerned(customers + other.customers, contactPersons + other.contactPersons);
			}
		}
	}
}
