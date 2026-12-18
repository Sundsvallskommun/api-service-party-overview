package se.sundsvall.partyoverview.service.protection;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.Period;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import java.util.zip.CRC32;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.dept44.requestid.RequestId;
import se.sundsvall.partyoverview.integration.db.ContactRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository.CustomerState;
import se.sundsvall.partyoverview.integration.db.CustomerRepository.IdentifiedCustomer;
import se.sundsvall.partyoverview.integration.db.DeadlockRetry;
import se.sundsvall.partyoverview.integration.db.EnterpriseProfileRepository;
import se.sundsvall.partyoverview.integration.db.EnterpriseProfileRepository.ProfileOwner;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.MissingPerson;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.PersonKey;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.PersonToCheck;
import se.sundsvall.partyoverview.integration.db.SourceObjectRepository;
import se.sundsvall.partyoverview.integration.db.model.ContactSource;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.service.CustomerDeletion;
import se.sundsvall.partyoverview.service.PartyLookup;
import se.sundsvall.partyoverview.service.model.LockKey;
import se.sundsvall.partyoverview.service.model.LogContext;
import se.sundsvall.partyoverview.service.model.RegistryAnswer;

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
 * When an integration does not answer, what it concerns is left as it is and is checked again the next night. A refusal
 * from an integration, such as Citizen's 401, ends its pass, since every later call would be refused too. A batch that
 * fails for another reason is logged and skipped, and the other batches still run. A batch that cannot be read ends its
 * pass. The later passes run in all three cases. Nothing that Citizen or LegalEntity answers, and no partyId, is
 * logged.
 */
@Service
public class ProtectionRefreshService {

	private static final Logger LOG = LoggerFactory.getLogger(ProtectionRefreshService.class);
	private static final int TOMBSTONE_DAYS = 30;

	private final CustomerRepository customerRepository;
	private final ContactRepository contactRepository;
	private final RegistryPersonRepository registryPersonRepository;
	private final SourceObjectRepository sourceObjectRepository;
	private final EnterpriseProfileRepository enterpriseProfileRepository;
	private final CustomerDeletion customerDeletion;
	private final ProtectionRefreshWriter protectionRefreshWriter;
	private final PartyLookup partyLookup;
	private final DeadlockRetry deadlockRetry;
	private final ProtectionProperties properties;
	private final Clock clock;
	private final boolean refetchProfiles;

	public ProtectionRefreshService(final CustomerRepository customerRepository, final ContactRepository contactRepository,
		final RegistryPersonRepository registryPersonRepository, final SourceObjectRepository sourceObjectRepository,
		final EnterpriseProfileRepository enterpriseProfileRepository, final CustomerDeletion customerDeletion, final ProtectionRefreshWriter protectionRefreshWriter,
		final PartyLookup partyLookup, final DeadlockRetry deadlockRetry, final ProtectionProperties properties, final Clock clock,
		@Value("${integration.registry-changes.queue:}") final String registryChangesQueue) {
		this.customerRepository = customerRepository;
		this.contactRepository = contactRepository;
		this.registryPersonRepository = registryPersonRepository;
		this.sourceObjectRepository = sourceObjectRepository;
		this.enterpriseProfileRepository = enterpriseProfileRepository;
		this.customerDeletion = customerDeletion;
		this.protectionRefreshWriter = protectionRefreshWriter;
		this.partyLookup = partyLookup;
		this.deadlockRetry = deadlockRetry;
		this.properties = properties;
		this.clock = clock;
		this.refetchProfiles = registryChangesQueue == null || registryChangesQueue.isBlank();
	}

	/**
	 * Runs the nightly check. Is not to be called in a transaction.
	 *
	 * @throws IllegalStateException when anything in the run failed, after every pass has run, so that the scheduled job's
	 *                               health shows the failure until a run succeeds
	 */
	public void refresh() {
		final var started = OffsetDateTime.now(systemDefault()).truncatedTo(MICROS);
		final var context = LogContext.scheduler(RequestId.get());
		final var failures = new Failures();

		deleteUnusedCustomers(context, failures);
		purgeTombstones(failures);
		refreshCompanies(context, failures);
		cleanRegistryPersons(context, failures);
		refreshPersons(context, started, failures);

		if (failures.count() > 0) {
			throw new IllegalStateException("Failures in the nightly check: " + failures.count() + ". What failed is tried again in the next run");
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
	public static boolean isInNotFoundBackoff(final OffsetDateTime notFoundChecked, final LocalDate night, final Period backoff, final ZoneId zone) {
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
	public static boolean isRefetchNight(final String customerId, final LocalDate night, final int days) {
		final var crc = new CRC32();
		crc.update(customerId.getBytes(UTF_8));
		return crc.getValue() % days == Math.floorMod(night.toEpochDay(), days);
	}

	private void deleteUnusedCustomers(final LogContext context, final Failures failures) {
		final var pass = "customers without content";
		final var deleted = forEachBatch(pass, failures,
			(afterId, limit) -> customerRepository.findUnusedAfter(afterId, ContactSource.REST, ObjectType.CUSTOMER, limit), IdentifiedCustomer::getId,
			customers -> deleteIfUnused(context, pass, failures, customers));
		LOG.info("The nightly check deleted {} customers that had nothing left", deleted);
	}

	/**
	 * Deletes each customer that still has nothing that keeps it, in its own transaction, so that a customer that fails is
	 * counted and skipped and the others are still deleted.
	 *
	 * @return the number of customers deleted
	 */
	private int deleteIfUnused(final LogContext context, final String pass, final Failures failures, final List<IdentifiedCustomer> customers) {
		var deleted = 0;
		for (final var customer : customers) {
			try {
				if (Boolean.TRUE.equals(deadlockRetry.execute(() -> customerDeletion.lockAndDeleteIfUnused(context, customer.getMunicipalityId(), customer.getPartyId())))) {
					deleted++;
				}
			} catch (final RuntimeException e) {
				failures.failed(pass, "customer", e);
			}
		}
		return deleted;
	}

	private void purgeTombstones(final Failures failures) {
		final var before = ZonedDateTime.now(clock).minusDays(TOMBSTONE_DAYS).toOffsetDateTime();
		final var purged = forEachBatch("tombstones", failures,
			(afterId, limit) -> sourceObjectRepository.findTombstoneIdsAfter(ObjectType.CUSTOMER, before, afterId, limit), id -> id,
			ids -> deadlockRetry.execute(() -> sourceObjectRepository.deleteTombstonesByIdIn(ids, before)));
		LOG.info("The nightly check purged {} tombstones for CUSTOMER", purged);
	}

	private void refreshCompanies(final LogContext context, final Failures failures) {
		final var night = LocalDate.now(clock);
		final var noAnswers = new NoAnswers();
		final var notFound = new AtomicInteger();
		final var found = forEachBatch("companies", failures,
			(afterId, limit) -> customerRepository.findStatesByPartyTypeAndIdGreaterThanOrderByIdAsc(ENTERPRISE, afterId, limit), CustomerState::getId,
			companies -> {
				final var answers = select(companies, night).stream()
					.map(company -> lookUp(company.state(), company.profile(), noAnswers))
					.flatMap(Optional::stream)
					.toList();
				if (answers.isEmpty()) {
					return 0;
				}
				final var written = deadlockRetry.execute(() -> protectionRefreshWriter.writeCompanies(context, answers));
				notFound.addAndGet(written.notFound());
				return written.found();
			});
		noAnswers.log("companies");
		LOG.info("The nightly check wrote LegalEntity's answers for {} company customers, and marked {} that LegalEntity does not know", found, notFound);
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

	/**
	 * @return what LegalEntity, and Citizen for a sole trader's owner, answered, or empty when LegalEntity did not answer
	 */
	private Optional<CompanyAnswer> lookUp(final CustomerState state, final boolean profile, final NoAnswers noAnswers) {
		final var key = new LockKey(state.getMunicipalityId(), state.getPartyId());
		final var called = OffsetDateTime.now(systemDefault()).truncatedTo(MICROS);
		final var noAnswer = new AtomicBoolean();
		final Consumer<String> onNoAnswer = noAnswers::add;
		final var legalEntity = partyLookup.legalEntity(key.municipalityId(), key.partyId(), onNoAnswer.andThen(_ -> noAnswer.set(true)));
		if (noAnswer.get()) {
			return Optional.empty();
		}
		if (legalEntity.isEmpty()) {
			return Optional.of(CompanyAnswer.notFound(key, called));
		}
		if (state.isRegistryPartyUnknown()) {
			final var ownership = partyLookup.newEnterprise(key.municipalityId(), null, legalEntity, called, onNoAnswer, onNoAnswer);
			return Optional.of(new CompanyAnswer(key, called, legalEntity.get(), ownership, ownership.profile()));
		}
		final var fetchedProfile = profile ? partyLookup.profile(key.municipalityId(), legalEntity.get(), called, onNoAnswer, onNoAnswer).orElse(null) : null;
		return Optional.of(new CompanyAnswer(key, called, legalEntity.get(), null, fetchedProfile));
	}

	private void cleanRegistryPersons(final LogContext context, final Failures failures) {
		final var deleted = forEachBatch("persons that nothing points at", failures, registryPersonRepository::findUnreferencedAfter, PersonKey::getId,
			persons -> deadlockRetry.execute(() -> protectionRefreshWriter.deleteUnreferencedPersons(persons)));
		final var created = recreatePersons(context, failures, customerRepository::findMissingPersonsAfter)
			+ recreatePersons(context, failures, contactRepository::findMissingPersonsAfter);
		LOG.info("The nightly check deleted {} persons that nothing points at, and created {} that were missing", deleted, created);
	}

	private int recreatePersons(final LogContext context, final Failures failures, final BatchReader<MissingPerson> missingPersons) {
		return forEachBatch("persons that are missing", failures, missingPersons, MissingPerson::getPartyId,
			persons -> deadlockRetry.execute(() -> protectionRefreshWriter.recreatePersons(context, persons)));
	}

	private void refreshPersons(final LogContext context, final OffsetDateTime started, final Failures failures) {
		final var noAnswers = new NoAnswers();
		final var written = forEachBatch("persons", failures, (afterId, limit) -> registryPersonRepository.findByIdGreaterThanAndCheckedIsNullOrIdGreaterThanAndCheckedLessThanOrderByIdAsc(afterId, afterId, started, limit),
			PersonToCheck::getId,
			persons -> {
				final var answers = lookUp(persons, noAnswers);
				return answers.isEmpty() ? 0 : deadlockRetry.execute(() -> protectionRefreshWriter.writePersons(context, answers));
			});
		noAnswers.log("persons");
		LOG.info("The nightly check wrote Citizen's answers for {} persons", written);
	}

	/**
	 * Calls Citizen once per municipality of the persons.
	 *
	 * @return the answers for the persons whose municipality Citizen answered for
	 */
	private List<PersonAnswer> lookUp(final List<PersonToCheck> persons, final NoAnswers noAnswers) {
		final var byMunicipality = new TreeMap<String, List<String>>();
		persons.forEach(person -> byMunicipality.computeIfAbsent(person.getMunicipalityId(), _ -> new ArrayList<>()).add(person.getPartyId()));
		final var answers = new ArrayList<PersonAnswer>();
		byMunicipality.forEach((municipalityId, partyIds) -> {
			final var checked = OffsetDateTime.now(systemDefault());
			partyLookup.citizens(municipalityId, partyIds, integration -> noAnswers.add(integration, partyIds.size()))
				.ifPresent(citizens -> partyIds.forEach(partyId -> {
					final var citizen = citizens.get(partyId.toLowerCase(Locale.ROOT));
					answers.add(new PersonAnswer(partyId, municipalityId,
						citizen != null ? RegistryAnswer.of(citizen, checked) : RegistryAnswer.noRecord(checked), citizen));
				}));
		});
		return answers;
	}

	/**
	 * Goes through a pass in batches of {@code protection.batch-size}, in the order of a unique key, and hands each batch
	 * that is not empty to the handler, until a batch is not full. Each batch is read after the last key of the batch
	 * before, so a batch whose handler fails is skipped and not read again. A batch that cannot be read ends the pass,
	 * since the key to go on from is unknown, and so does a refusal from an integration. Every failure is counted in
	 * {@code failures}.
	 *
	 * @param  pass     what the pass goes through, for the log
	 * @param  failures the run's failures
	 * @param  reader   reads the batch after a key
	 * @param  keyOf    the key of a row in a batch
	 * @param  handler  handles a batch and counts what it did
	 * @return          the sum of what the handler counted for the batches that did not fail
	 */
	private <T> int forEachBatch(final String pass, final Failures failures, final BatchReader<T> reader, final Function<T, String> keyOf,
		final ToIntFunction<List<T>> handler) {
		final var limit = Limit.of(properties.batchSize());
		var afterKey = "";
		var total = 0;
		List<T> batch;
		do {
			try {
				batch = reader.read(afterKey, limit);
			} catch (final RuntimeException e) {
				failures.readFailed(pass, e);
				return total;
			}
			if (!batch.isEmpty()) {
				try {
					total += handler.applyAsInt(batch);
				} catch (final ClientProblem refusal) {
					failures.refused(pass, refusal);
					return total;
				} catch (final RuntimeException e) {
					failures.failed(pass, "batch", e);
				}
				afterKey = keyOf.apply(batch.getLast());
			}
		} while (batch.size() == properties.batchSize());
		return total;
	}

	/**
	 * A company to look up.
	 *
	 * @param state   what the company was selected by
	 * @param profile true if its profile is to be fetched
	 */
	private record SelectedCompany(CustomerState state, boolean profile) {
	}

	/**
	 * Reads the batch of a pass that comes after a key.
	 */
	@FunctionalInterface
	private interface BatchReader<T> {

		List<T> read(String afterKey, Limit limit);
	}

	/**
	 * Counts the run's failures: the batches, and in the pass over customers without content the customers, that failed,
	 * the batches that could not be read, and the refusals that ended a pass. Each failure is logged without what it
	 * concerns: a refusal from Citizen or LegalEntity with its detail, which names only the integration and the status,
	 * and any other failure only by its class, since its message can hold a partyId.
	 */
	private static final class Failures {

		private int count;

		/**
		 * Counts and logs a batch, or a customer, that failed and is skipped.
		 *
		 * @param part "batch" or "customer"
		 */
		void failed(final String pass, final String part, final RuntimeException failure) {
			count++;
			LOG.warn("A {} in the nightly check's pass over {} failed ({}) and is skipped until the next run", part, pass, failure.getClass().getSimpleName());
		}

		/**
		 * Counts and logs a refusal from an integration, which ends the pass.
		 */
		void refused(final String pass, final ClientProblem refusal) {
			count++;
			LOG.error("A call in the nightly check's pass over {} was refused ({}), so the rest of the pass is skipped until the next run", pass, refusal.getDetail());
		}

		/**
		 * Counts and logs a batch that could not be read, which ends the pass.
		 */
		void readFailed(final String pass, final RuntimeException failure) {
			count++;
			LOG.warn("A batch in the nightly check's pass over {} could not be read ({}), so the rest of the pass is skipped until the next run", pass,
				failure.getClass().getSimpleName());
		}

		int count() {
			return count;
		}
	}

	/**
	 * Counts what was left as it is because an integration did not answer, per integration, and logs it on WARN without
	 * partyIds.
	 */
	private static final class NoAnswers {

		private final Map<String, Integer> counts = new TreeMap<>();

		void add(final String integration) {
			add(integration, 1);
		}

		void add(final String integration, final int concerned) {
			counts.merge(integration, concerned, Integer::sum);
		}

		void log(final String pass) {
			counts.forEach((integration, count) -> LOG.warn("{} did not answer in the nightly check's pass over {}. Lookups concerned: {}. "
				+ "They are made again in the next run", integration, pass, count));
		}
	}
}
