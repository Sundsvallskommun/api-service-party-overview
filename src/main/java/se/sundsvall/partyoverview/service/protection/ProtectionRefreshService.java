package se.sundsvall.partyoverview.service.protection;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.Period;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.CRC32;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import se.sundsvall.dept44.requestid.RequestId;
import se.sundsvall.partyoverview.integration.db.ContactRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository.CustomerState;
import se.sundsvall.partyoverview.integration.db.CustomerRepository.IdentifiedCustomer;
import se.sundsvall.partyoverview.integration.db.EnterpriseProfileRepository;
import se.sundsvall.partyoverview.integration.db.EnterpriseProfileRepository.ProfileOwner;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.MissingPerson;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.PersonKey;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.PersonToCheck;
import se.sundsvall.partyoverview.integration.db.SourceObjectRepository;
import se.sundsvall.partyoverview.integration.db.model.ContactSource;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.transaction.DeadlockRetry;
import se.sundsvall.partyoverview.integration.exception.AccessRefusedProblem;
import se.sundsvall.partyoverview.service.configuration.ProtectionProperties;
import se.sundsvall.partyoverview.service.customer.CustomerDeletion;
import se.sundsvall.partyoverview.service.model.LogContext;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MICROS;
import static java.util.stream.Collectors.toSet;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.ENTERPRISE;

/**
 * The nightly check of protected identity (§5.4). A run goes through these passes in order, each in batches of
 * {@code protection.batch-size} with keyset, so that a batch that fails is not selected again in the same run:
 * <ol>
 * <li>Customers that have nothing that keeps them are deleted, each in its own transaction.</li>
 * <li>Tombstones for {@code CUSTOMER} in {@code source_object} are purged 30 days after they became tombstones.</li>
 * <li>Company customers are looked up in LegalEntity when they have {@code registry_party_unknown}, no profile or no
 * name, or, while the change queue is not configured, when it is their night to fetch the profile again. A company is
 * left out until the night that comes {@code protection.legal-entity-not-found-backoff} after the night of
 * LegalEntity's 404.</li>
 * <li>Rows in {@code registry_person} that neither a customer nor a contact row points at are deleted, and rows that
 * are missing are created with {@code UNKNOWN}.</li>
 * <li>Every row in {@code registry_person} that has not been checked since the run started is looked up in Citizen,
 * with one call per municipality and batch.</li>
 * </ol>
 * Citizen and LegalEntity are called outside the transactions, which {@link DeadlockRetry} runs with READ COMMITTED.
 * When an integration does not answer, what it concerns is left as it is and is checked again the next night. An
 * {@link AccessRefusedProblem}, such as for Citizen's 401, ends its pass, since every later call would be refused too.
 * A company or a person whose lookup fails for another reason, such as a 400, and a batch that fails, are logged and
 * skipped, and the others still run. A batch that cannot be read ends its pass. The later passes run in every case. No
 * details that Citizen or LegalEntity answers with are logged, and a partyId only for a customer or a person that fails
 * on its own.
 */
@Service
public class ProtectionRefreshService {

	private static final Logger LOG = LoggerFactory.getLogger(ProtectionRefreshService.class);
	private static final int TOMBSTONE_DAYS = 30;
	private static final String COMPANIES = "companies";

	private final CustomerRepository customerRepository;
	private final ContactRepository contactRepository;
	private final RegistryPersonRepository registryPersonRepository;
	private final SourceObjectRepository sourceObjectRepository;
	private final EnterpriseProfileRepository enterpriseProfileRepository;
	private final CustomerDeletion customerDeletion;
	private final ProtectionRefreshWriter protectionRefreshWriter;
	private final RefreshLookup refreshLookup;
	private final DeadlockRetry deadlockRetry;
	private final ProtectionProperties properties;
	private final Clock clock;
	private final boolean refetchProfiles;

	public ProtectionRefreshService(final CustomerRepository customerRepository, final ContactRepository contactRepository,
		final RegistryPersonRepository registryPersonRepository, final SourceObjectRepository sourceObjectRepository,
		final EnterpriseProfileRepository enterpriseProfileRepository, final CustomerDeletion customerDeletion, final ProtectionRefreshWriter protectionRefreshWriter,
		final RefreshLookup refreshLookup, final DeadlockRetry deadlockRetry, final ProtectionProperties properties, final Clock clock,
		@Value("${integration.registry-changes.queue:}") final String registryChangesQueue) {
		this.customerRepository = customerRepository;
		this.contactRepository = contactRepository;
		this.registryPersonRepository = registryPersonRepository;
		this.sourceObjectRepository = sourceObjectRepository;
		this.enterpriseProfileRepository = enterpriseProfileRepository;
		this.customerDeletion = customerDeletion;
		this.protectionRefreshWriter = protectionRefreshWriter;
		this.refreshLookup = refreshLookup;
		this.deadlockRetry = deadlockRetry;
		this.properties = properties;
		this.clock = clock;
		this.refetchProfiles = registryChangesQueue == null || registryChangesQueue.isBlank();
	}

	/**
	 * Runs the nightly check. Is not to be called in a transaction.
	 *
	 * @throws IllegalStateException when anything in the run failed, after every pass has run, so that the scheduled job's
	 *                               health shows the failure, with the partyIds that failed on their own, until a run
	 *                               succeeds
	 */
	public void refresh() {
		final var started = OffsetDateTime.now(systemDefault()).truncatedTo(MICROS);
		final var context = LogContext.scheduler(RequestId.get());
		final var run = new RefreshRun(properties.batchSize());

		deleteUnusedCustomers(context, run);
		purgeTombstones(run);
		refreshCompanies(context, run);
		cleanRegistryPersons(context, run);
		refreshPersons(context, started, run);

		if (run.failures() > 0) {
			throw new IllegalStateException(run.summary());
		}
	}

	/**
	 * Tells whether a company is still left out after LegalEntity answered 404. The backoff is counted in nights, from
	 * the date of the 404 in the clock's zone, so that a 404 a few minutes into a run is not still in the backoff on the
	 * night that the backoff ends.
	 *
	 * @param  notFoundChecked when the call that LegalEntity answered 404 started, or null
	 * @param  night           the night's date
	 * @param  backoff         {@code protection.legal-entity-not-found-backoff}
	 * @param  zone            the clock's zone
	 * @return                 true if the night is before the date of the 404 plus the backoff
	 */
	static boolean isInNotFoundBackoff(final OffsetDateTime notFoundChecked, final LocalDate night, final Period backoff, final ZoneId zone) {
		return notFoundChecked != null && night.isBefore(notFoundChecked.atZoneSameInstant(zone).toLocalDate().plus(backoff));
	}

	/**
	 * Tells by the customer's id which night its profile is fetched again, so that the profiles are spread evenly over
	 * the interval also when they were all fetched the same day.
	 *
	 * @param  customerId the customer's id
	 * @param  night      the night's date
	 * @param  days       the days in {@code protection.profile-refresh-interval}
	 * @return            true if the CRC-32 of the id and the night's day number are equal modulo the days
	 */
	static boolean isRefetchNight(final String customerId, final LocalDate night, final int days) {
		final var crc = new CRC32();
		crc.update(customerId.getBytes(UTF_8));
		return crc.getValue() % days == Math.floorMod(night.toEpochDay(), days);
	}

	private void deleteUnusedCustomers(final LogContext context, final RefreshRun run) {
		final var pass = "customers without content";
		final var deleted = run.forEachBatch(pass,
			(afterId, limit) -> customerRepository.findUnusedAfter(afterId, ContactSource.REST, ObjectType.CUSTOMER, limit), IdentifiedCustomer::getId,
			customers -> deleteIfUnused(context, pass, run, customers));
		LOG.info("The nightly check deleted {} customers that had nothing left", deleted);
	}

	/**
	 * Deletes each customer that still has nothing that keeps it, in its own transaction, so that a customer that fails is
	 * counted and skipped and the others are still deleted.
	 *
	 * @return the number of customers deleted
	 */
	private int deleteIfUnused(final LogContext context, final String pass, final RefreshRun run, final List<IdentifiedCustomer> customers) {
		var deleted = 0;
		for (final var customer : customers) {
			try {
				if (Boolean.TRUE.equals(deadlockRetry.execute(() -> customerDeletion.lockAndDeleteIfUnused(context, customer.getMunicipalityId(), customer.getPartyId())))) {
					deleted++;
				}
			} catch (final RuntimeException e) {
				run.failed(pass, "customer", customer.getPartyId(), e);
			}
		}
		return deleted;
	}

	private void purgeTombstones(final RefreshRun run) {
		final var before = ZonedDateTime.now(clock).minusDays(TOMBSTONE_DAYS).toOffsetDateTime();
		final var purged = run.forEachBatch("tombstones",
			(afterId, limit) -> sourceObjectRepository.findTombstoneIdsAfter(ObjectType.CUSTOMER, before, afterId, limit), id -> id,
			ids -> deadlockRetry.execute(() -> sourceObjectRepository.deleteTombstonesByIdIn(ids, before)));
		LOG.info("The nightly check purged {} tombstones for CUSTOMER", purged);
	}

	private void refreshCompanies(final LogContext context, final RefreshRun run) {
		final var night = LocalDate.now(clock);
		final var unanswered = new UnansweredLookups();
		final var notFound = new AtomicInteger();
		final var found = run.forEachBatch(COMPANIES,
			(afterId, limit) -> customerRepository.findStatesByPartyTypeAndIdGreaterThanOrderByIdAsc(ENTERPRISE, afterId, limit), CustomerState::getId,
			companies -> {
				final var answers = select(companies, night).stream()
					.map(company -> lookUp(company, unanswered, run))
					.flatMap(Optional::stream)
					.toList();
				if (answers.isEmpty()) {
					return 0;
				}
				final var written = deadlockRetry.execute(() -> protectionRefreshWriter.writeCompanies(context, answers));
				notFound.addAndGet(written.notFound());
				return written.found();
			});
		unanswered.log(COMPANIES);
		LOG.info("The nightly check wrote LegalEntity's answers for {} company customers, and marked {} that LegalEntity does not know", found, notFound);
	}

	/**
	 * Looks up a company. One that fails is counted and skipped, so that the others are still looked up.
	 *
	 * @return the answer, or empty when the lookup failed or LegalEntity did not answer
	 */
	private Optional<CompanyAnswer> lookUp(final SelectedCompany company, final UnansweredLookups unanswered, final RefreshRun run) {
		try {
			return refreshLookup.lookUpCompany(company.state(), company.profile(), unanswered);
		} catch (final AccessRefusedProblem refusal) {
			throw refusal;
		} catch (final RuntimeException e) {
			run.failed(COMPANIES, "company", company.state().getPartyId(), e);
			return Optional.empty();
		}
	}

	/**
	 * @return the companies to look up, each with whether its profile is to be fetched
	 */
	private List<SelectedCompany> select(final List<CustomerState> companies, final LocalDate night) {
		final var withProfile = enterpriseProfileRepository.findOwnersByCustomerIdIn(companies.stream().map(CustomerState::getId).toList()).stream()
			.map(ProfileOwner::getCustomerId)
			.collect(toSet());
		final var selected = new ArrayList<SelectedCompany>();
		for (final var state : companies) {
			if (isInNotFoundBackoff(state.getLegalEntityNotFoundChecked(), night, properties.legalEntityNotFoundBackoff(), clock.getZone())) {
				continue;
			}
			final var profile = !withProfile.contains(state.getId()) || (refetchProfiles && isRefetchNight(state.getId(), night, properties.profileRefreshDays()));
			if (profile || state.isRegistryPartyUnknown() || state.getNameAddressSourceModified() == null) {
				selected.add(new SelectedCompany(state, profile));
			}
		}
		return selected;
	}

	private void cleanRegistryPersons(final LogContext context, final RefreshRun run) {
		final var deleted = run.forEachBatch("persons that nothing points at", registryPersonRepository::findUnreferencedAfter, PersonKey::getId,
			persons -> deadlockRetry.execute(() -> protectionRefreshWriter.deleteUnreferencedPersons(persons)));
		final var created = recreatePersons(context, run, customerRepository::findMissingPersonsAfter)
			+ recreatePersons(context, run, contactRepository::findMissingPersonsAfter);
		LOG.info("The nightly check deleted {} persons that nothing points at, and created {} that were missing", deleted, created);
	}

	private int recreatePersons(final LogContext context, final RefreshRun run, final RefreshRun.BatchReader<MissingPerson> missingPersons) {
		return run.forEachBatch("persons that are missing", missingPersons, MissingPerson::getPartyId,
			persons -> deadlockRetry.execute(() -> protectionRefreshWriter.recreatePersons(context, persons)));
	}

	private void refreshPersons(final LogContext context, final OffsetDateTime started, final RefreshRun run) {
		final var unanswered = new UnansweredLookups();
		final var written = run.forEachBatch(RefreshLookup.PERSONS, (afterId, limit) -> registryPersonRepository.findByIdGreaterThanAndCheckedIsNullOrIdGreaterThanAndCheckedLessThanOrderByIdAsc(afterId, afterId, started, limit),
			PersonToCheck::getId,
			persons -> {
				final var answers = refreshLookup.lookUpPersons(persons, unanswered, run);
				return answers.isEmpty() ? 0 : deadlockRetry.execute(() -> protectionRefreshWriter.writePersons(context, answers));
			});
		unanswered.log(RefreshLookup.PERSONS);
		LOG.info("The nightly check wrote Citizen's answers for {} persons", written);
	}

	/**
	 * A company to look up.
	 *
	 * @param state   what the company was selected by
	 * @param profile true if its profile is to be fetched
	 */
	private record SelectedCompany(CustomerState state, boolean profile) {
	}
}
