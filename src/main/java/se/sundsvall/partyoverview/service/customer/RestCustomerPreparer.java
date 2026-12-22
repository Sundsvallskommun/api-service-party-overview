package se.sundsvall.partyoverview.service.customer;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.service.model.FetchedProfile;
import se.sundsvall.partyoverview.service.model.NewCustomer;
import se.sundsvall.partyoverview.service.model.PreparedCustomer;
import se.sundsvall.partyoverview.service.model.RegistryAnswer;
import se.sundsvall.partyoverview.service.model.ResolvedParty.EnterpriseParty;
import se.sundsvall.partyoverview.service.model.ResolvedParty.PrivateParty;
import se.sundsvall.partyoverview.service.party.PartyLookup;
import se.sundsvall.partyoverview.service.party.PartyResolver;

import static java.time.ZoneId.systemDefault;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.ENTERPRISE;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;

/**
 * Looks up in Citizen and LegalEntity what a write over REST needs to create its customer (§3.6, §7.2), before the
 * transaction of {@link RestCustomerWriter}.
 */
@Component
public class RestCustomerPreparer {

	private static final Logger LOG = LoggerFactory.getLogger(RestCustomerPreparer.class);
	private static final String PARTY_NOT_FOUND = "Neither Citizen nor LegalEntity knows the party";

	private final CustomerRepository customerRepository;
	private final PartyResolver partyResolver;
	private final PartyLookup partyLookup;

	public RestCustomerPreparer(final CustomerRepository customerRepository, final PartyResolver partyResolver, final PartyLookup partyLookup) {
		this.customerRepository = customerRepository;
		this.partyResolver = partyResolver;
		this.partyLookup = partyLookup;
	}

	/**
	 * Looks up what is needed to create the customer when it does not exist. Is not to be called in a transaction, since
	 * it calls Citizen and LegalEntity:
	 * <ul>
	 * <li>A person that Citizen knows is {@code PRIVATE}, with Citizen's name, address and status.</li>
	 * <li>A company that only LegalEntity knows is {@code ENTERPRISE}, with LegalEntity's name, addresses and profile.
	 * A sole trader's owner is looked up and gets the population register's status. When the owner or the officers
	 * cannot be looked up, since Citizen or LegalEntity did not answer, the customer is still created, with an unknown
	 * owner or without a profile, and the integration is logged on WARN without partyIds.</li>
	 * </ul>
	 *
	 * @param  municipalityId   the municipality
	 * @param  partyId          the customer's partyId
	 * @return                  the customer to lock or create
	 * @throws ThrowableProblem 404 when neither Citizen nor LegalEntity knows the partyId, 503 when either does not
	 *                          answer while the party type is decided, and 502 when it refuses the call
	 */
	public PreparedCustomer prepare(final String municipalityId, final String partyId) {
		final var existing = customerRepository.findByMunicipalityIdAndPartyId(municipalityId, partyId);
		if (existing.isPresent()) {
			return PreparedCustomer.existing(municipalityId, partyId, existing.get().getPartyType());
		}
		final var fetched = OffsetDateTime.now(systemDefault());
		final var party = partyResolver.resolve(municipalityId, partyId).orElseThrow(() -> Problem.notFound(PARTY_NOT_FOUND));
		return switch (party) {
			case final PrivateParty person -> new PreparedCustomer(municipalityId, partyId, PRIVATE, party, new NewCustomer(partyId, false, null),
				Map.of(partyId, RegistryAnswer.of(person.citizen(), fetched)));
			case final EnterpriseParty company -> prepareEnterprise(municipalityId, partyId, company, fetched);
		};
	}

	private PreparedCustomer prepareEnterprise(final String municipalityId, final String partyId, final EnterpriseParty company, final OffsetDateTime fetched) {
		final var noAnswers = new NoAnswers();
		final var newCustomer = partyLookup.newEnterprise(municipalityId, null, Optional.of(company.legalEntity()), fetched, noAnswers::customer,
			noAnswers::officer);
		final var personPartyIds = new TreeSet<String>();
		Optional.ofNullable(newCustomer.registryPartyId()).ifPresent(personPartyIds::add);
		final var officerPartyIds = Optional.ofNullable(newCustomer.profile()).map(FetchedProfile::officerRegistryPartyIds).orElse(List.of());
		personPartyIds.addAll(officerPartyIds);
		final var registryAnswers = partyLookup.registryAnswers(municipalityId, personPartyIds, (integration, unanswered) -> {
			if (unanswered.contains(newCustomer.registryPartyId())) {
				noAnswers.customer(integration);
			}
			officerPartyIds.stream().filter(unanswered::contains).forEach(_ -> noAnswers.officer(integration));
		});
		noAnswers.log();
		return new PreparedCustomer(municipalityId, partyId, ENTERPRISE, company, newCustomer, registryAnswers);
	}

	/**
	 * Counts, per integration, whether a new company customer gets an unknown owner or no profile, and how many of its
	 * officers get an unverified protection, because Citizen or LegalEntity did not answer.
	 */
	private static final class NoAnswers {

		private final Map<String, Concerned> concerned = new TreeMap<>();

		void customer(final String integration) {
			concerned.merge(integration, new Concerned(1, 0), (counted, _) -> new Concerned(1, counted.officers()));
		}

		void officer(final String integration) {
			concerned.merge(integration, new Concerned(0, 1), (counted, _) -> new Concerned(counted.customers(), counted.officers() + 1));
		}

		/**
		 * Logs one WARN per integration that did not answer, without partyIds.
		 */
		void log() {
			concerned.forEach((integration, count) -> LOG.warn("{} did not answer while a new company customer was looked up over REST. "
				+ "Customers concerned: {}, officers concerned: {}", integration, count.customers(), count.officers()));
		}

		/**
		 * @param customers 1 when the new customer is concerned, since the write has one customer, otherwise 0
		 * @param officers  the number of officers concerned
		 */
		private record Concerned(long customers, long officers) {
		}
	}
}
