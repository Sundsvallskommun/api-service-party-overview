package se.sundsvall.partyoverview.service.technicallog;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.Period;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.health.contributor.Status;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.Application;
import se.sundsvall.partyoverview.integration.db.TechnicalLogRepository;
import se.sundsvall.partyoverview.scheduler.TechnicalLogRetentionScheduler;
import se.sundsvall.partyoverview.service.configuration.TechnicalLogProperties;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Deletes and purges the technical log against the database, in batches of two rows: the deletions over REST, the
 * nightly purge with the clock moved, and ShedLock around the purge. The rows are inserted with {@code created} in UTC,
 * as the application stores it. The parties have no customer, as after a deletion of the customer.
 */
@SpringBootTest(classes = Application.class, properties = {
	"technical-log.delete-batch-size=2",
	"technical-log.retention=P1Y"
})
@ActiveProfiles("junit")
@ExtendWith(OutputCaptureExtension.class)
class TechnicalLogDeletionDatabaseTest {

	private static final String MUNICIPALITY_ID = "2262";
	private static final String OTHER_MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = UUID.randomUUID().toString();
	private static final String OTHER_PARTY_ID = UUID.randomUUID().toString();
	private static final Identifier CALLER = Identifier.create().withType(Identifier.Type.AD_ACCOUNT).withValue("joe01doe").withTypeString("adAccount");
	/** 03:00 in Stockholm, when the purge runs */
	private static final Instant NOW = Instant.parse("2026-12-16T02:00:00Z");
	private static final ZoneId ZONE = ZoneId.of("Europe/Stockholm");
	private static final String JOB_NAME = "technical-log-retention";

	@MockitoBean
	private Clock clock;

	@Autowired
	private TechnicalLogService technicalLogService;

	@Autowired
	private TechnicalLogRetentionScheduler scheduler;

	@Autowired
	private TechnicalLogRepository technicalLogRepository;

	@Autowired
	private HealthEndpoint healthEndpoint;

	@Autowired
	private TechnicalLogProperties properties;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@BeforeEach
	void setUp() {
		// Flyway creates the table in production, and the junit profile's schema from the entities does not have it
		jdbcTemplate.execute("""
			create table if not exists shedlock (
			    name       varchar(64)  not null,
			    lock_until timestamp(3) not null,
			    locked_at  timestamp(3) not null default current_timestamp(3),
			    locked_by  varchar(255) not null,
			    primary key (name)
			) engine = InnoDB""");
		emptyTables();
		setClock(NOW);
	}

	@AfterEach
	void tearDown() {
		emptyTables();
	}

	/**
	 * Each batch is committed before the next starts, so another connection sees the rows of the earlier batches gone.
	 */
	@Test
	void aPartysRowsAreDeletedInBatchesOfATransactionEach(final CapturedOutput output) {
		IntStream.rangeClosed(1, 5).forEach(day -> insert(MUNICIPALITY_ID, PARTY_ID, "2026-01-0" + day + " 00:00:00"));
		final var kept = List.of(insert(MUNICIPALITY_ID, OTHER_PARTY_ID, "2026-01-01 00:00:00"), insert(OTHER_MUNICIPALITY_ID, PARTY_ID, "2026-01-01 00:00:00"));
		final var batchSizes = new CopyOnWriteArrayList<Integer>();
		final var committedBeforeEachBatch = new CopyOnWriteArrayList<Integer>();
		final MethodInterceptor recordBatches = invocation -> {
			if ("deleteAllByIdIn".equals(invocation.getMethod().getName())) {
				batchSizes.add(((Collection<?>) invocation.getArguments()[0]).size());
				committedBeforeEachBatch.add(CompletableFuture.supplyAsync(() -> count(MUNICIPALITY_ID, PARTY_ID)).join());
			}
			return invocation.proceed();
		};
		final var advised = (Advised) technicalLogRepository;
		advised.addAdvice(0, recordBatches);
		try {
			technicalLogService.deletePartyLog(MUNICIPALITY_ID, PARTY_ID.toUpperCase(Locale.ROOT), null, CALLER);
		} finally {
			advised.removeAdvice(recordBatches);
		}

		assertThat(remaining()).containsExactlyInAnyOrderElementsOf(kept);
		assertThat(batchSizes).containsExactly(2, 2, 1);
		assertThat(committedBeforeEachBatch).containsExactly(5, 3, 1);
		assertThat(output)
			.contains("The technical log was deleted over REST by joe01doe; type=adAccount: municipality 2262, createdBefore null, one party: true, rows deleted: 5")
			.doesNotContain(PARTY_ID);
	}

	/**
	 * The point in time is given in summer time, two hours ahead of UTC. A row created at that instant is not older.
	 */
	@Test
	void aPartysRowsCreatedBeforeAPointInTimeAreDeleted(final CapturedOutput output) {
		insert(MUNICIPALITY_ID, PARTY_ID, "2024-01-01 00:00:00");
		insert(MUNICIPALITY_ID, PARTY_ID, "2025-06-01 09:59:59.999");
		final var kept = List.of(
			insert(MUNICIPALITY_ID, PARTY_ID, "2025-06-01 10:00:00"),
			insert(MUNICIPALITY_ID, PARTY_ID, "2026-01-01 00:00:00"),
			insert(MUNICIPALITY_ID, OTHER_PARTY_ID, "2024-01-01 00:00:00"),
			insert(OTHER_MUNICIPALITY_ID, PARTY_ID, "2024-01-01 00:00:00"));

		technicalLogService.deletePartyLog(MUNICIPALITY_ID, PARTY_ID, OffsetDateTime.parse("2025-06-01T12:00:00+02:00"), CALLER);

		assertThat(remaining()).containsExactlyInAnyOrderElementsOf(kept);
		assertThat(output).contains("createdBefore 2025-06-01T12:00+02:00, one party: true, rows deleted: 2");
	}

	@Test
	void aMunicipalitysRowsCreatedBeforeAPointInTimeAreDeleted(final CapturedOutput output) {
		IntStream.rangeClosed(1, 3).forEach(day -> {
			insert(MUNICIPALITY_ID, PARTY_ID, "2024-12-0" + day + " 00:00:00");
			insert(MUNICIPALITY_ID, OTHER_PARTY_ID, "2024-12-0" + day + " 00:00:00");
		});
		final var kept = List.of(
			insert(MUNICIPALITY_ID, PARTY_ID, "2025-01-01 00:00:00"),
			insert(OTHER_MUNICIPALITY_ID, PARTY_ID, "2024-12-01 00:00:00"),
			insert(OTHER_MUNICIPALITY_ID, OTHER_PARTY_ID, "2020-01-01 00:00:00"));

		technicalLogService.deleteMunicipalityLog(MUNICIPALITY_ID, OffsetDateTime.parse("2025-01-01T00:00:00Z"), CALLER);

		assertThat(remaining()).containsExactlyInAnyOrderElementsOf(kept);
		assertThat(output).contains("municipality 2262, createdBefore 2025-01-01T00:00Z, one party: false, rows deleted: 6");
	}

	/**
	 * The retention is a year in this test's configuration. The cutoff at 03:00 in winter time is 02:00 in UTC a year
	 * earlier, and a row created at the cutoff is kept until the clock has moved past it.
	 */
	@Test
	void thePurgeDeletesTheRowsOlderThanTheRetentionInEveryMunicipality(final CapturedOutput output) {
		insert(MUNICIPALITY_ID, PARTY_ID, "2025-12-16 01:59:59.999");
		insert(OTHER_MUNICIPALITY_ID, OTHER_PARTY_ID, "2020-01-01 00:00:00");
		insert(MUNICIPALITY_ID, OTHER_PARTY_ID, "2019-01-01 00:00:00");
		final var atTheCutoff = insert(MUNICIPALITY_ID, PARTY_ID, "2025-12-16 02:00:00");
		final var newer = insert(OTHER_MUNICIPALITY_ID, PARTY_ID, "2026-06-01 00:00:00");

		scheduler.purge();

		assertThat(properties.retention()).isEqualTo(Period.ofYears(1));
		assertThat(remaining()).containsExactlyInAnyOrder(atTheCutoff, newer);
		assertThat(output).contains("The retention purge deleted 3 rows created before 2025-12-16T03:00+01:00 from the technical log");

		setClock(NOW.plus(Duration.ofDays(1)));
		scheduler.purge();

		assertThat(remaining()).containsExactly(newer);
	}

	@Test
	void aFailedPurgeRestrictsTheJobsHealthUntilALaterRunSucceeds() {
		final MethodInterceptor failTheRead = invocation -> {
			if ("findIdsByCreatedBefore".equals(invocation.getMethod().getName())) {
				throw new IllegalStateException("The purge fails");
			}
			return invocation.proceed();
		};
		final var advised = (Advised) technicalLogRepository;
		advised.addAdvice(0, failTheRead);
		try {
			scheduler.purge();
		} finally {
			advised.removeAdvice(failTheRead);
		}

		assertThat(healthEndpoint.healthForPath("dept44CompositeScheduler", JOB_NAME).getStatus()).isEqualTo(new Status("RESTRICTED"));

		scheduler.purge();

		assertThat(healthEndpoint.healthForPath("dept44CompositeScheduler", JOB_NAME).getStatus()).isEqualTo(Status.UP);
	}

	/**
	 * The first run waits inside its first batch while the second is started. ShedLock skips the second, which reads
	 * nothing, and the first then deletes the rows.
	 */
	@Test
	void aSecondRunWhileTheFirstIsInProgressIsSkipped() throws Exception {
		insert(MUNICIPALITY_ID, PARTY_ID, "2019-01-01 00:00:00");
		final var reads = new AtomicInteger();
		final var firstReading = new CountDownLatch(1);
		final var release = new CountDownLatch(1);
		final MethodInterceptor holdTheFirstRun = invocation -> {
			if ("findIdsByCreatedBefore".equals(invocation.getMethod().getName()) && reads.incrementAndGet() == 1) {
				firstReading.countDown();
				assertThat(release.await(30, SECONDS)).isTrue();
			}
			return invocation.proceed();
		};
		final var advised = (Advised) technicalLogRepository;
		advised.addAdvice(0, holdTheFirstRun);
		try {
			final var first = CompletableFuture.runAsync(scheduler::purge);
			try {
				assertThat(firstReading.await(30, SECONDS)).isTrue();

				scheduler.purge();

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

		assertThat(remaining()).isEmpty();
		assertThat(reads).hasValue(1);
	}

	private void setClock(final Instant instant) {
		when(clock.instant()).thenReturn(instant);
		when(clock.getZone()).thenReturn(ZONE);
	}

	/**
	 * @return the row's id
	 */
	private String insert(final String municipalityId, final String partyId, final String createdInUtc) {
		final var id = UUID.randomUUID().toString();
		jdbcTemplate.update("insert into technical_log (id, municipality_id, party_id, channel, outcome, created) values (?, ?, ?, 'REST', 'CUSTOMER_DELETED', ?)", id,
			municipalityId, partyId, createdInUtc);
		return id;
	}

	private List<String> remaining() {
		return jdbcTemplate.queryForList("select id from technical_log", String.class);
	}

	private int count(final String municipalityId, final String partyId) {
		final var count = jdbcTemplate.queryForObject("select count(*) from technical_log where municipality_id = ? and party_id = ?", Integer.class, municipalityId, partyId);
		return count == null ? 0 : count;
	}

	/**
	 * Empties the log and releases the job's lock, if a test left it held. The lock's row is kept, since ShedLock only
	 * updates a row that it has once created.
	 */
	private void emptyTables() {
		jdbcTemplate.update("delete from technical_log");
		jdbcTemplate.update("update shedlock set lock_until = utc_timestamp(3) where name = ?", JOB_NAME);
	}
}
