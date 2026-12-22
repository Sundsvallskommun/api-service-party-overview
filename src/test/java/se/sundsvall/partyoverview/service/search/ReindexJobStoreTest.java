package se.sundsvall.partyoverview.service.search;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.integration.db.SearchReindexJobRepository;
import se.sundsvall.partyoverview.integration.db.SearchReindexJobRepository.JobId;
import se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus;
import se.sundsvall.partyoverview.integration.db.model.SearchReindexJobEntity;
import se.sundsvall.partyoverview.integration.db.transaction.DeadlockRetry;
import se.sundsvall.partyoverview.service.configuration.SearchProperties;

import static java.time.ZoneOffset.UTC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.COMPLETED;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.RUNNING;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReindexJobStoreTest {

	private static final Instant NOW = Instant.parse("2026-12-18T10:00:00Z");
	private static final OffsetDateTime NOW_UTC = NOW.atOffset(UTC);
	private static final Duration LOCK_AT_MOST_FOR = Duration.ofMinutes(5);
	private static final String JOB_ID = "7d4c2b1a-3e5f-4a6b-8c7d-9e0f1a2b3c4d";

	@Mock
	private SearchReindexJobRepository jobRepository;

	@Mock
	private DeadlockRetry deadlockRetry;

	private ReindexJobStore store;

	@BeforeEach
	void setup() {
		store = new ReindexJobStore(jobRepository, deadlockRetry, new SearchProperties(Duration.ofSeconds(5), null, new SearchProperties.Reindex(LOCK_AT_MOST_FOR)),
			Clock.fixed(NOW, UTC));
		when(deadlockRetry.execute(any())).thenAnswer(invocation -> ((Supplier<?>) invocation.getArgument(0)).get());
		when(jobRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.<SearchReindexJobEntity>getArgument(0).withId(JOB_ID).withCreated(NOW_UTC));
	}

	@Test
	void createInterruptsTheRunningJobsAndKeepsTheTenLatestEndedOnes() {
		when(jobRepository.findIdsByStatusNotOrderByCreatedDescIdDesc(RUNNING)).thenReturn(IntStream.range(0, 12).<JobId>mapToObj(i -> () -> "job-" + i).toList());

		final var job = store.create("joe01doe");

		assertThat(job.getId()).isEqualTo(JOB_ID);
		assertThat(job.getStatus()).isEqualTo("RUNNING");
		assertThat(job.getCreatedBy()).isEqualTo("joe01doe");
		assertThat(job.getCreated()).isEqualTo(NOW_UTC);
		assertThat(job.getFinished()).isNull();
		verify(jobRepository).interruptRunning(NOW_UTC);
		verify(jobRepository).deleteAllByIdInBatch(List.of("job-10", "job-11"));
	}

	@Test
	void createDeletesNothingWithTenEndedJobs() {
		when(jobRepository.findIdsByStatusNotOrderByCreatedDescIdDesc(RUNNING)).thenReturn(IntStream.range(0, 10).<JobId>mapToObj(i -> () -> "job-" + i).toList());

		store.create("joe01doe");

		verify(jobRepository, never()).deleteAllByIdInBatch(any());
	}

	@Test
	void finishSurvivesAFailure() {
		when(jobRepository.finish(any(), any(), any())).thenThrow(new IllegalStateException("database"));

		assertThatNoException().isThrownBy(() -> store.finish(JOB_ID, COMPLETED, 0));
	}

	@Test
	void beatWritesTheHeartbeatAndSurvivesAFailure() {
		store.beat(JOB_ID);
		verify(jobRepository).beat(JOB_ID, NOW_UTC);

		when(jobRepository.beat(any(), any())).thenThrow(new IllegalStateException("database"));
		assertThatNoException().isThrownBy(() -> store.beat(JOB_ID));
	}

	@Test
	void getJobsShowsARunningJobWithAnOldHeartbeatAsInterrupted() {
		when(jobRepository.findAllByOrderByCreatedDescIdDesc()).thenReturn(List.of(
			job("1", RUNNING, NOW_UTC.minusMinutes(1), null),
			job("2", RUNNING, NOW_UTC.minus(LOCK_AT_MOST_FOR).minusSeconds(1), null),
			job("3", COMPLETED, NOW_UTC.minusDays(1), NOW_UTC.minusDays(1))));

		final var jobs = store.getJobs();

		assertThat(jobs).extracting("id", "status", "finished").containsExactly(
			tuple("1", "RUNNING", null),
			tuple("2", "INTERRUPTED", NOW_UTC.minus(LOCK_AT_MOST_FOR).minusSeconds(1)),
			tuple("3", "COMPLETED", NOW_UTC.minusDays(1)));
	}

	@Test
	void getJob() {
		when(jobRepository.findById(JOB_ID)).thenReturn(Optional.of(job(JOB_ID, COMPLETED, NOW_UTC, NOW_UTC)));

		assertThat(store.getJob(JOB_ID).getStatus()).isEqualTo("COMPLETED");
	}

	@Test
	void getJobThatIsMissing() {
		assertThatThrownBy(() -> store.getJob(JOB_ID))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(NOT_FOUND);
				assertThat(problem.getDetail()).isEqualTo(ReindexJobStore.JOB_NOT_FOUND);
			});
	}

	private static SearchReindexJobEntity job(final String id, final ReindexJobStatus status, final OffsetDateTime heartbeat,
		final OffsetDateTime finished) {
		return SearchReindexJobEntity.create().withId(id).withStatus(status).withHeartbeat(heartbeat).withFinished(finished).withCreatedBy("joe01doe").withCreated(heartbeat);
	}
}
