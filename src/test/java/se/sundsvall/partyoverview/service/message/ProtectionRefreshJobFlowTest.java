package se.sundsvall.partyoverview.service.message;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.health.actuate.endpoint.IndicatedHealthDescriptor;
import org.springframework.boot.health.contributor.Status;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataAccessResourceFailureException;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.dept44.exception.ServerProblem;
import se.sundsvall.partyoverview.integration.db.ProtectionRefreshHealthIndicator;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.scheduler.ProtectionRefreshScheduler;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.boot.health.contributor.Status.DOWN;
import static org.springframework.boot.health.contributor.Status.UP;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;
import static se.sundsvall.partyoverview.service.message.MessageTestData.COMPANY;
import static se.sundsvall.partyoverview.service.message.MessageTestData.MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P1;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P2;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P3;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P4;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOURCE;

/**
 * The nightly check as a job: ShedLock, the batches that fail and the health indicator (§5.4, §12.3).
 */
@ExtendWith(OutputCaptureExtension.class)
class ProtectionRefreshJobFlowTest extends AbstractProtectionRefreshFlowTest {

	private static final Status RESTRICTED = new Status("RESTRICTED");
	private static final Duration HOUR = Duration.ofHours(1);
	private static final String[] SCHEDULER_HEALTH = {
		"dept44CompositeScheduler", JOB_NAME
	};

	@Autowired
	private ProtectionRefreshScheduler scheduler;

	@Autowired
	private ProtectionRefreshHealthIndicator healthIndicator;

	@Autowired
	private HealthEndpoint healthEndpoint;

	/**
	 * The first run waits in its first read while the second is started. ShedLock skips the second, which reads nothing,
	 * and the first then checks the person.
	 */
	@Test
	void aSecondRunWhileTheFirstIsInProgressIsSkipped() throws Exception {
		privateCustomer(P1, UNKNOWN);
		insertRegistryPerson(P1, UNKNOWN);
		citizenLevels.put(P1, NONE);
		final var reads = new AtomicInteger();
		final var firstReading = new CountDownLatch(1);
		final var release = new CountDownLatch(1);
		final MethodInterceptor holdTheFirstRun = invocation -> {
			if ("findUnusedAfter".equals(invocation.getMethod().getName()) && reads.incrementAndGet() == 1) {
				firstReading.countDown();
				assertThat(release.await(30, SECONDS)).isTrue();
			}
			return invocation.proceed();
		};
		final var advised = (Advised) customerRepository;
		advised.addAdvice(0, holdTheFirstRun);
		try {
			final var first = CompletableFuture.runAsync(scheduler::refresh);
			try {
				assertThat(firstReading.await(30, SECONDS)).isTrue();

				scheduler.refresh();

				assertThat(reads).hasValue(1);
				assertThat(jdbcTemplate.queryForObject("select count(*) from shedlock where name = ? and lock_until > utc_timestamp(3)", Integer.class, JOB_NAME))
					.isOne();
			} finally {
				release.countDown();
			}
			first.get(30, SECONDS);
		} finally {
			advised.removeAdvice(holdTheFirstRun);
		}

		assertThat(reads).hasValue(1);
		assertThat(customer(P1)).containsEntry("protection_level", "NONE");
	}

	/**
	 * The rows are read in id order, so P1 and P2 are in the first batch and P3 in the second. The first batch fails
	 * when it is written. It is not selected again, the second batch is written, and the run fails at the end.
	 */
	@Test
	void aBatchThatFailsIsNotSelectedAgainInTheSameRunAndTheOtherBatchesRun(final CapturedOutput output) {
		Stream.of(P1, P2, P3).forEach(partyId -> {
			privateCustomer(partyId, UNKNOWN);
			citizenLevels.put(partyId, NONE);
		});
		insertRegistryPersonWithId("00000000-0000-4000-8000-000000000001", P1, UNKNOWN);
		insertRegistryPersonWithId("00000000-0000-4000-8000-000000000002", P2, UNKNOWN);
		insertRegistryPersonWithId("00000000-0000-4000-8000-000000000003", P3, UNKNOWN);
		final var writes = new AtomicInteger();
		final MethodInterceptor failTheFirstBatch = invocation -> {
			if ("writePersons".equals(invocation.getMethod().getName()) && writes.incrementAndGet() == 1) {
				throw new IllegalStateException("The batch fails");
			}
			return invocation.proceed();
		};
		final var advised = (Advised) protectionRefreshWriter;
		advised.addAdvice(0, failTheFirstBatch);
		final Throwable thrown;
		try {
			thrown = catchThrowable(this::run);
		} finally {
			advised.removeAdvice(failTheFirstBatch);
		}

		assertThat(thrown)
			.isInstanceOf(IllegalStateException.class)
			.hasMessage("Batches of the nightly check that failed: 1. They are tried again in the next run");
		assertThat(writes).hasValue(2);
		Stream.of(P1, P2).forEach(partyId -> {
			assertThat(registryPerson(partyId)).containsEntry("checked", null);
			assertThat(customer(partyId)).containsEntry("protection_level", "UNKNOWN");
		});
		assertThat(customer(P3)).containsEntry("protection_level", "NONE");
		assertThat(output)
			.contains("A batch in the nightly check's pass over persons failed (IllegalStateException) and is skipped until the next run")
			.doesNotContain("The batch fails", P1, P2);
	}

	/**
	 * The companies cannot be read, so the pass over them ends, and the persons are still checked.
	 */
	@Test
	void aBatchThatCannotBeReadEndsItsPassAndTheLaterPassesRun(final CapturedOutput output) {
		insertEngagement(insertCompany(COMPANY, null, true), "errand-company");
		privateCustomer(P1, UNKNOWN);
		insertRegistryPerson(P1, UNKNOWN);
		citizenLevels.put(P1, NONE);
		final MethodInterceptor failTheRead = invocation -> {
			if ("findStatesByPartyTypeAndIdGreaterThanOrderByIdAsc".equals(invocation.getMethod().getName())) {
				throw new DataAccessResourceFailureException("The connection is lost");
			}
			return invocation.proceed();
		};
		final var advised = (Advised) customerRepository;
		advised.addAdvice(0, failTheRead);
		final Throwable thrown;
		try {
			thrown = catchThrowable(this::run);
		} finally {
			advised.removeAdvice(failTheRead);
		}

		assertThat(thrown)
			.isInstanceOf(IllegalStateException.class)
			.hasMessage("Batches of the nightly check that failed: 1. They are tried again in the next run");
		assertThat(customer(COMPANY)).containsEntry("registry_party_unknown", true);
		assertThat(customer(P1)).containsEntry("protection_level", "NONE");
		assertThat(output)
			.contains("A batch in the nightly check's pass over companies could not be read (DataAccessResourceFailureException), "
				+ "so the rest of the pass is skipped until the next run")
			.doesNotContain("The connection is lost");
	}

	/**
	 * The job's own indicator, which dept44 keeps for the scheduled job, shows a run with a failed batch until a later run
	 * succeeds, without the job being stopped.
	 */
	@Test
	void aRunWithAFailedBatchRestrictsTheJobsHealthUntilALaterRunSucceeds() {
		privateCustomer(P1, UNKNOWN);
		insertRegistryPerson(P1, UNKNOWN);
		citizenLevels.put(P1, NONE);
		final MethodInterceptor failTheBatch = invocation -> {
			if ("writePersons".equals(invocation.getMethod().getName())) {
				throw new IllegalStateException("The batch fails");
			}
			return invocation.proceed();
		};
		final var advised = (Advised) protectionRefreshWriter;
		advised.addAdvice(0, failTheBatch);
		try {
			scheduler.refresh();
		} finally {
			advised.removeAdvice(failTheBatch);
		}

		assertThat(healthEndpoint.healthForPath(SCHEDULER_HEALTH))
			.isInstanceOfSatisfying(IndicatedHealthDescriptor.class, health -> {
				assertThat(health.getStatus()).isEqualTo(RESTRICTED);
				assertThat(health.getDetails()).containsEntry("Reason", "Batches of the nightly check that failed: 1. They are tried again in the next run");
			});
		assertThat(customer(P1)).containsEntry("protection_level", "UNKNOWN");

		scheduler.refresh();

		assertThat(healthEndpoint.healthForPath(SCHEDULER_HEALTH).getStatus()).isEqualTo(UP);
		assertThat(customer(P1)).containsEntry("protection_level", "NONE");
	}

	/**
	 * The first attempt's changes are rolled back, so the level is changed and logged once.
	 */
	@Test
	void aBatchThatFailsOnADeadlockIsRunAgain(final CapturedOutput output) {
		privateCustomer(P1, UNKNOWN);
		insertRegistryPerson(P1, UNKNOWN);
		citizenLevels.put(P1, SECRECY_MARKING);
		final var failed = new AtomicBoolean();
		final MethodInterceptor failOnce = invocation -> {
			if ("writePersons".equals(invocation.getMethod().getName()) && failed.compareAndSet(false, true)) {
				throw new CannotAcquireLockException("Deadlock found when trying to get lock");
			}
			return invocation.proceed();
		};
		final var advised = (Advised) protectionRefreshWriter;
		advised.addAdvice(0, failOnce);
		try {
			run();
		} finally {
			advised.removeAdvice(failOnce);
		}

		assertThat(failed).isTrue();
		assertThat(output).contains("The transaction failed in attempt 1 of 3 (CannotAcquireLockException) and is run again");
		assertThat(customer(P1)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(outcomes(P1)).containsExactly("PROTECTION_CHANGED");
	}

	/**
	 * A person on each side of the limit, both of one that has been checked and of one that has never been checked.
	 */
	@Test
	void theIndicatorCountsThePersonsNotCheckedInTime() {
		final var now = Instant.now();
		insertRegistryPerson(P1, NONE);
		setChecked(P1, now.minus(HOUR.multipliedBy(29)));
		insertRegistryPerson(P2, NONE);
		setChecked(P2, now.minus(HOUR.multipliedBy(31)));
		insertRegistryPerson(P3, NONE);
		setCreated(P3, now.minus(HOUR.multipliedBy(29)));
		insertRegistryPerson(P4, NONE);
		setCreated(P4, now.minus(HOUR.multipliedBy(31)));

		final var health = healthIndicator.health();

		assertThat(health.getStatus()).isEqualTo(DOWN);
		assertThat(health.getDetails()).isEqualTo(Map.of("personsNotCheckedInTime", 2L));
	}

	static Stream<Arguments> citizenFailures() {
		return Stream.of(
			arguments(new ClientProblem(BAD_GATEWAY, "Citizen answered 401 Unauthorized"),
				"A batch in the nightly check's pass over persons failed, since a call was refused (Citizen answered 401 Unauthorized), and is skipped until the next run"),
			arguments(new ServerProblem(BAD_GATEWAY, "Citizen answered 502 Bad Gateway"),
				"Citizen did not answer in the nightly check's pass over persons. Lookups concerned: 2. They are made again in the next run"));
	}

	/**
	 * Citizen fails for every batch while a party role is unclassified, which restricts the health. P1 was created 31 hours
	 * ago and P2 now. When a later run succeeds, P1, whom Citizen has no record for, counts as checked.
	 */
	@ParameterizedTest
	@MethodSource("citizenFailures")
	void theIndicatorIsDownWhileCitizenFailsAndUpWhenALaterRunSucceeds(final RuntimeException failure, final String logged, final CapturedOutput output) {
		addRole(SOURCE, null, "WITNESS", "UNCLASSIFIED");
		privateCustomer(P1, UNKNOWN);
		insertRegistryPerson(P1, UNKNOWN);
		setCreated(P1, Instant.now().minus(HOUR.multipliedBy(31)));
		privateCustomer(P2, UNKNOWN);
		insertRegistryPerson(P2, UNKNOWN);
		citizenFailures.put(P1, failure);
		citizenFailures.put(P2, failure);

		catchThrowable(this::run);

		assertThat(output).contains(logged).doesNotContain(P1, P2);
		assertThat(registryPerson(P1)).containsEntry("checked", null);
		assertThat(registryPerson(P2)).containsEntry("checked", null);
		assertThat(healthIndicator.health().getStatus()).isEqualTo(DOWN);
		assertThat(healthIndicator.health().getDetails()).isEqualTo(Map.of("personsNotCheckedInTime", 1L));
		assertThat(healthEndpoint.healthForPath("protectionRefresh").getStatus()).isEqualTo(DOWN);
		assertThat(healthEndpoint.health().getStatus()).isEqualTo(DOWN);
		assertThat(healthEndpoint.healthForPath("liveness").getStatus()).isEqualTo(UP);
		assertThat(healthEndpoint.healthForPath("readiness").getStatus()).isEqualTo(UP);

		citizenFailures.clear();
		citizenLevels.put(P2, NONE);
		run();

		assertThat(registryPerson(P1)).containsEntry("protection", "UNKNOWN");
		assertThat(registryPerson(P1).get("checked")).isNotNull();
		assertThat(healthIndicator.health().getStatus()).isEqualTo(UP);
		assertThat(healthEndpoint.health().getStatus()).isEqualTo(RESTRICTED);
	}

	/**
	 * Inserts a private customer that has an engagement, so that the cleanup keeps it.
	 */
	private void privateCustomer(final String partyId, final ProtectionLevel level) {
		insertEngagement(insertCustomer(MUNICIPALITY_ID, partyId, "PRIVATE", level, partyId), "errand-" + partyId);
	}
}
