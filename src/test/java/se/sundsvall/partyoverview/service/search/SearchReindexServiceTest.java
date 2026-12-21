package se.sundsvall.partyoverview.service.search;

import jakarta.persistence.EntityManagerFactory;
import java.net.ConnectException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import net.javacrumbs.shedlock.core.ExtensibleLockProvider;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import net.javacrumbs.shedlock.support.KeepAliveLockProvider;
import org.hibernate.search.mapper.orm.Search;
import org.hibernate.search.mapper.orm.mapping.SearchMapping;
import org.hibernate.search.mapper.orm.massindexing.MassIndexer;
import org.hibernate.search.mapper.orm.schema.management.SearchSchemaManager;
import org.hibernate.search.mapper.orm.scope.SearchScope;
import org.hibernate.search.mapper.pojo.massindexing.MassIndexingFailureHandler;
import org.hibernate.search.util.common.SearchException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.integration.db.DeadlockRetry;
import se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository;
import se.sundsvall.partyoverview.integration.db.SearchReindexJobRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus;
import se.sundsvall.partyoverview.integration.db.model.SearchReindexJobEntity;

import static java.time.ZoneOffset.UTC;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.COMPLETED;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.FAILED;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.RUNNING;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SearchReindexServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-18T10:00:00Z");
	private static final OffsetDateTime NOW_UTC = NOW.atOffset(UTC);
	private static final Duration LOCK_AT_MOST_FOR = Duration.ofMinutes(5);
	private static final SearchProperties.Relay RELAY = new SearchProperties.Relay(500, Duration.ofMinutes(4), Duration.ofSeconds(10), Duration.ofHours(1));
	private static final String JOB_ID = "7d4c2b1a-3e5f-4a6b-8c7d-9e0f1a2b3c4d";

	@Mock
	private EntityManagerFactory entityManagerFactory;

	@Mock
	private SearchSchemaManager schemaManager;

	@Mock
	private ExtensibleLockProvider lockProvider;

	@Mock
	private SimpleLock lock;

	@Mock
	private SearchAvailability availability;

	@Mock
	private SearchReindexJobRepository jobRepository;

	@Mock
	private SearchIndexQueueRepository queueRepository;

	@Mock
	private DeadlockRetry deadlockRetry;

	private SearchReindexService service;

	@BeforeEach
	void setup() {
		service = new SearchReindexService(entityManagerFactory, lockProvider, availability, jobRepository, queueRepository, deadlockRetry,
			new SearchProperties(Duration.ofSeconds(5), RELAY, new SearchProperties.Reindex(LOCK_AT_MOST_FOR)), Clock.fixed(NOW, UTC), Duration.ZERO);
		when(deadlockRetry.execute(any())).thenAnswer(invocation -> ((Supplier<?>) invocation.getArgument(0)).get());
	}

	@AfterEach
	void tearDown() {
		service.shutdown();
	}

	@Test
	void needsALockProviderThatCanExtendItsLocks() {
		final var plainLockProvider = mock(LockProvider.class);
		final var properties = new SearchProperties(Duration.ofSeconds(5), RELAY, new SearchProperties.Reindex(LOCK_AT_MOST_FOR));
		final var clock = Clock.systemUTC();

		assertThatIllegalStateException().isThrownBy(() -> new SearchReindexService(entityManagerFactory, plainLockProvider, availability, jobRepository, queueRepository,
			deadlockRetry, properties, clock));
	}

	@Test
	void startSavesTheJobAfterTheLockIsTakenAndRunsIt() {
		when(lockProvider.lock(any())).thenReturn(Optional.of(lock));
		final var ended = IntStream.range(0, 12).mapToObj(i -> "job-" + i).toList();
		when(jobRepository.findIdsByStatusNotOrderByCreatedDesc(RUNNING)).thenReturn(ended);
		when(jobRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.<SearchReindexJobEntity>getArgument(0).withId(JOB_ID).withCreated(NOW_UTC));
		when(jobRepository.finish(any(), any(), any())).thenReturn(1);

		final var job = service.start("joe01doe");

		assertThat(job.getId()).isEqualTo(JOB_ID);
		assertThat(job.getStatus()).isEqualTo("RUNNING");
		assertThat(job.getCreatedBy()).isEqualTo("joe01doe");
		assertThat(job.getCreated()).isEqualTo(NOW_UTC);
		assertThat(job.getFinished()).isNull();
		verify(availability).verifyEnabled();
		verify(jobRepository).interruptRunning(NOW_UTC);
		verify(jobRepository).deleteAllByIdInBatch(List.of("job-10", "job-11"));
		final var configuration = ArgumentCaptor.forClass(LockConfiguration.class);
		verify(lockProvider).lock(configuration.capture());
		assertThat(configuration.getValue().getName()).isEqualTo(SearchIndexRelay.LOCK_NAME);
		assertThat(configuration.getValue().getLockAtMostFor()).isEqualTo(LOCK_AT_MOST_FOR);
		// Hibernate Search is not started here, so the job fails on its own thread, and releases the lock
		await().atMost(5, SECONDS).untilAsserted(() -> verify(lock).unlock());
		verify(jobRepository).finish(JOB_ID, FAILED, NOW_UTC);
	}

	@Test
	void startKeepsTheTenLatestEndedJobs() {
		when(lockProvider.lock(any())).thenReturn(Optional.of(lock));
		when(jobRepository.findIdsByStatusNotOrderByCreatedDesc(RUNNING)).thenReturn(IntStream.range(0, 10).mapToObj(i -> "job-" + i).toList());
		when(jobRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.<SearchReindexJobEntity>getArgument(0).withId(JOB_ID));

		service.start("joe01doe");

		verify(jobRepository, never()).deleteAllByIdInBatch(any());
		await().atMost(5, SECONDS).untilAsserted(() -> verify(lock).unlock());
	}

	@Test
	void startReleasesTheLockWhenTheJobCannotBeSaved() {
		when(lockProvider.lock(any())).thenReturn(Optional.of(lock));
		when(jobRepository.saveAndFlush(any())).thenThrow(new IllegalStateException("database"));

		assertThatIllegalStateException().isThrownBy(() -> service.start("joe01doe"));

		verify(lock).unlock();
	}

	@Test
	void startGives409WhenAJobRuns() {
		when(jobRepository.existsByStatusAndHeartbeatAfter(RUNNING, NOW_UTC.minus(LOCK_AT_MOST_FOR))).thenReturn(true);

		assertThatThrownBy(() -> service.start("joe01doe"))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(CONFLICT);
				assertThat(problem.getDetail()).isEqualTo(SearchReindexService.JOB_RUNNING);
			});
		verifyNoInteractions(lockProvider);
	}

	@Test
	void theLockIsTakenThroughAProviderThatKeepsItAlive() {
		final var properties = new SearchProperties(Duration.ofSeconds(5), RELAY, new SearchProperties.Reindex(LOCK_AT_MOST_FOR));
		try (final var keepAlive = mockConstruction(KeepAliveLockProvider.class, (provider, context) -> {
			assertThat(context.arguments().getFirst()).isSameAs(lockProvider);
			when(provider.lock(any())).thenReturn(Optional.empty());
		})) {
			final var keptAlive = new SearchReindexService(entityManagerFactory, lockProvider, availability, jobRepository, queueRepository, deadlockRetry, properties,
				Clock.fixed(NOW, UTC), Duration.ZERO);
			try {
				assertThatThrownBy(() -> keptAlive.start("joe01doe")).isInstanceOf(ThrowableProblem.class);
			} finally {
				keptAlive.shutdown();
			}

			assertThat(keepAlive.constructed()).hasSize(1);
			verify(keepAlive.constructed().getFirst(), times(SearchReindexService.LOCK_ATTEMPTS)).lock(any());
			verifyNoInteractions(lockProvider);
		}
	}

	@Test
	void startGives409WhenTheRelayKeepsTheLock() {
		when(lockProvider.lock(any())).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.start("joe01doe"))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(CONFLICT);
				assertThat(problem.getDetail()).isEqualTo(SearchReindexService.RELAY_RUNNING);
			});
		verify(lockProvider, times(SearchReindexService.LOCK_ATTEMPTS)).lock(any());
		verify(jobRepository, never()).saveAndFlush(any());
	}

	@Test
	void startGives409WhenInterruptedWhileWaitingForTheLock() {
		when(lockProvider.lock(any())).thenReturn(Optional.empty());
		final var waiting = new SearchReindexService(entityManagerFactory, lockProvider, availability, jobRepository, queueRepository, deadlockRetry,
			new SearchProperties(Duration.ofSeconds(5), RELAY, new SearchProperties.Reindex(LOCK_AT_MOST_FOR)), Clock.fixed(NOW, UTC), Duration.ofSeconds(10));
		Thread.currentThread().interrupt();
		try {
			assertThatThrownBy(() -> waiting.start("joe01doe")).isInstanceOf(ThrowableProblem.class);
			assertThat(Thread.interrupted()).isTrue();
			verify(lockProvider).lock(any());
		} finally {
			waiting.shutdown();
		}
	}

	@Test
	void runDropsTheIndexThenDeletesTheQueueThenRebuildsTheIndex() throws InterruptedException {
		when(queueRepository.deleteSome(SearchReindexService.QUEUE_DELETE_BATCH_SIZE)).thenReturn(1_000, 1_000, 3);
		when(jobRepository.finish(any(), any(), any())).thenReturn(1);

		try (final var search = mockStatic(Search.class)) {
			final var massIndexer = massIndexer(search);

			service.run(JOB_ID, lock);

			// The queue is kept if the index cannot be dropped, and the marks made while MassIndexer runs are kept
			final var order = inOrder(schemaManager, queueRepository, massIndexer, jobRepository, lock);
			order.verify(schemaManager).dropAndCreate();
			order.verify(queueRepository, times(3)).deleteSome(anyInt());
			order.verify(massIndexer).startAndWait();
			order.verify(jobRepository).finish(JOB_ID, COMPLETED, NOW_UTC);
			order.verify(lock).unlock();
			verify(massIndexer).threadsToLoadObjects(SearchReindexService.THREADS_TO_LOAD_OBJECTS);
			verify(massIndexer, never()).dropAndCreateSchemaOnStart(anyBoolean());
		}
	}

	@Test
	void runKeepsTheQueueWhenTheIndexCannotBeDropped() throws InterruptedException {
		when(jobRepository.finish(any(), any(), any())).thenReturn(1);

		try (final var search = mockStatic(Search.class)) {
			final var massIndexer = massIndexer(search);
			doThrow(new SearchException("HSEARCH400007: cluster_block_exception")).when(schemaManager).dropAndCreate();

			service.run(JOB_ID, lock);

			verify(massIndexer, never()).startAndWait();
		}
		verify(queueRepository, never()).deleteSome(anyInt());
		verify(jobRepository).finish(JOB_ID, FAILED, NOW_UTC);
		verify(lock).unlock();
	}

	@Test
	void runCompletesTheJobWhenSomeCustomersCouldNotBeIndexed() throws InterruptedException {
		when(jobRepository.finish(any(), any(), any())).thenReturn(1);

		try (final var search = mockStatic(Search.class)) {
			final var massIndexer = massIndexer(search);
			final var entityFailure = ReindexFailureHandlerTest.entityFailure(new IllegalArgumentException("broken"), "c1");
			final var handler = ArgumentCaptor.forClass(MassIndexingFailureHandler.class);
			when(massIndexer.failureHandler(handler.capture())).thenReturn(massIndexer);
			doAnswer(_ -> {
				handler.getValue().handle(entityFailure);
				throw new SearchException("HSEARCH700000: 1 entities could not be indexed");
			}).when(massIndexer).startAndWait();

			service.run(JOB_ID, lock);
		}
		verify(queueRepository).markFailed("c1");
		verify(jobRepository).finish(JOB_ID, COMPLETED, NOW_UTC);
		verify(lock).unlock();
	}

	@Test
	void runFailsTheJobWhenMassIndexerFails() throws InterruptedException {
		when(jobRepository.finish(any(), any(), any())).thenReturn(1);

		try (final var search = mockStatic(Search.class)) {
			final var massIndexer = massIndexer(search);
			doThrow(new SearchException("HSEARCH400007: failed")).when(massIndexer).startAndWait();

			service.run(JOB_ID, lock);
		}
		verify(jobRepository).finish(JOB_ID, FAILED, NOW_UTC);
		verify(lock).unlock();
	}

	@Test
	void runStopsMassIndexerAtTheFirstOutage() throws InterruptedException {
		final var interruptedOnFinish = recordInterruptOnFinish();
		final var interruptedOnUnlock = recordInterruptOnUnlock();

		try (final var search = mockStatic(Search.class)) {
			final var massIndexer = massIndexer(search);
			final var outage = ReindexFailureHandlerTest.entityFailure(new SearchException("HSEARCH400588: Call failed", new ConnectException("refused")), "c1");
			final var handler = ArgumentCaptor.forClass(MassIndexingFailureHandler.class);
			when(massIndexer.failureHandler(handler.capture())).thenReturn(massIndexer);
			// MassIndexer runs on the job's thread, and ends with InterruptedException when the thread is interrupted
			doAnswer(_ -> {
				handler.getValue().handle(outage);
				if (Thread.interrupted()) {
					throw new InterruptedException();
				}
				return null;
			}).when(massIndexer).startAndWait();

			service.run(JOB_ID, lock);
		}
		assertThat(Thread.interrupted()).isTrue();
		verify(jobRepository).finish(JOB_ID, FAILED, NOW_UTC);
		verify(queueRepository, never()).markFailed(any());
		assertThat(interruptedOnFinish).isFalse();
		assertThat(interruptedOnUnlock).isFalse();
	}

	@Test
	void runFailsTheJobWhenTheFailureHandlerFailedIt() throws InterruptedException {
		final var interruptedOnFinish = recordInterruptOnFinish();

		try (final var search = mockStatic(Search.class)) {
			final var massIndexer = massIndexer(search);
			final var entityFailure = ReindexFailureHandlerTest.entityFailure(new IllegalArgumentException("broken"), "c1");
			final var failure = ReindexFailureHandlerTest.failure(new IllegalStateException("failed"));
			final var handler = ArgumentCaptor.forClass(MassIndexingFailureHandler.class);
			when(massIndexer.failureHandler(handler.capture())).thenReturn(massIndexer);
			// MassIndexer can also return with the interrupt set
			doAnswer(_ -> {
				handler.getValue().handle(entityFailure);
				handler.getValue().handle(failure);
				return null;
			}).when(massIndexer).startAndWait();

			service.run(JOB_ID, lock);
		}
		assertThat(Thread.interrupted()).isTrue();
		verify(jobRepository).finish(JOB_ID, FAILED, NOW_UTC);
		assertThat(interruptedOnFinish).isFalse();
	}

	@Test
	void runFailsTheJobWhenInterrupted() throws InterruptedException {
		final var interruptedOnFinish = recordInterruptOnFinish();
		final var interruptedOnUnlock = recordInterruptOnUnlock();

		try (final var search = mockStatic(Search.class)) {
			final var massIndexer = massIndexer(search);
			doAnswer(_ -> {
				Thread.currentThread().interrupt();
				throw new InterruptedException();
			}).when(massIndexer).startAndWait();

			service.run(JOB_ID, lock);
		}
		assertThat(Thread.interrupted()).isTrue();
		verify(jobRepository).finish(JOB_ID, FAILED, NOW_UTC);
		verify(lock).unlock();
		assertThat(interruptedOnFinish).isFalse();
		assertThat(interruptedOnUnlock).isFalse();
	}

	@Test
	void runReleasesTheLockWhenTheJobCannotBeSavedNorTheLockReleased() {
		when(queueRepository.deleteSome(anyInt())).thenThrow(new IllegalStateException("database"));
		when(jobRepository.finish(any(), any(), any())).thenThrow(new IllegalStateException("database"));
		doThrow(new IllegalStateException("database")).when(lock).unlock();

		assertThatNoException().isThrownBy(() -> service.run(JOB_ID, lock));

		verify(lock).unlock();
	}

	@Test
	void runWritesTheHeartbeatFiveTimesPerLockPeriod() throws InterruptedException {
		final var shortLock = new SearchReindexService(entityManagerFactory, lockProvider, availability, jobRepository, queueRepository, deadlockRetry,
			new SearchProperties(Duration.ofSeconds(5), RELAY, new SearchProperties.Reindex(Duration.ofMillis(100))), Clock.fixed(NOW, UTC), Duration.ZERO);
		final var beats = new AtomicInteger();
		when(jobRepository.beat(JOB_ID, NOW_UTC)).thenAnswer(_ -> beats.incrementAndGet());
		try (final var search = mockStatic(Search.class)) {
			final var massIndexer = massIndexer(search);
			// The job runs until five heartbeats, one every 20 ms, have been written
			doAnswer(_ -> {
				await().atMost(5, SECONDS).until(() -> beats.get() >= 5);
				return null;
			}).when(massIndexer).startAndWait();

			shortLock.run(JOB_ID, lock);
		} finally {
			shortLock.shutdown();
		}

		verify(jobRepository, atLeast(5)).beat(JOB_ID, NOW_UTC);
	}

	@Test
	void beatWritesTheHeartbeatAndSurvivesAFailure() {
		service.beat(JOB_ID);
		verify(jobRepository).beat(JOB_ID, NOW_UTC);

		when(jobRepository.beat(any(), any())).thenThrow(new IllegalStateException("database"));
		assertThatNoException().isThrownBy(() -> service.beat(JOB_ID));
	}

	@Test
	void getJobsShowsARunningJobWithAnOldHeartbeatAsInterrupted() {
		when(jobRepository.findAllByOrderByCreatedDescIdDesc()).thenReturn(List.of(
			job("1", RUNNING, NOW_UTC.minusMinutes(1), null),
			job("2", RUNNING, NOW_UTC.minus(LOCK_AT_MOST_FOR).minusSeconds(1), null),
			job("3", COMPLETED, NOW_UTC.minusDays(1), NOW_UTC.minusDays(1))));

		final var jobs = service.getJobs();

		assertThat(jobs).extracting("id", "status", "finished").containsExactly(
			tuple("1", "RUNNING", null),
			tuple("2", "INTERRUPTED", NOW_UTC.minus(LOCK_AT_MOST_FOR).minusSeconds(1)),
			tuple("3", "COMPLETED", NOW_UTC.minusDays(1)));
	}

	@Test
	void getJob() {
		when(jobRepository.findById(JOB_ID)).thenReturn(Optional.of(job(JOB_ID, COMPLETED, NOW_UTC, NOW_UTC)));

		assertThat(service.getJob(JOB_ID).getStatus()).isEqualTo("COMPLETED");
	}

	@Test
	void getJobThatIsMissing() {
		assertThatThrownBy(() -> service.getJob(JOB_ID))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(NOT_FOUND);
				assertThat(problem.getDetail()).isEqualTo(SearchReindexService.JOB_NOT_FOUND);
			});
	}

	@SuppressWarnings("unchecked")
	private MassIndexer massIndexer(final MockedStatic<Search> search) {
		final var mapping = mock(SearchMapping.class);
		final var scope = (SearchScope<CustomerEntity>) mock(SearchScope.class);
		final var massIndexer = mock(MassIndexer.class, RETURNS_SELF);
		search.when(() -> Search.mapping(entityManagerFactory)).thenReturn(mapping);
		when(mapping.scope(CustomerEntity.class)).thenReturn(scope);
		when(scope.schemaManager()).thenReturn(schemaManager);
		when(scope.massIndexer()).thenReturn(massIndexer);
		return massIndexer;
	}

	/**
	 * @return whether the thread was interrupted when the job was saved, which closes a virtual thread's connection
	 */
	private AtomicBoolean recordInterruptOnFinish() {
		final var interrupted = new AtomicBoolean(true);
		when(jobRepository.finish(any(), any(), any())).thenAnswer(_ -> {
			interrupted.set(Thread.currentThread().isInterrupted());
			return 1;
		});
		return interrupted;
	}

	private AtomicBoolean recordInterruptOnUnlock() {
		final var interrupted = new AtomicBoolean(true);
		doAnswer(_ -> {
			interrupted.set(Thread.currentThread().isInterrupted());
			return null;
		}).when(lock).unlock();
		return interrupted;
	}

	private static SearchReindexJobEntity job(final String id, final ReindexJobStatus status, final OffsetDateTime heartbeat,
		final OffsetDateTime finished) {
		return SearchReindexJobEntity.create().withId(id).withStatus(status).withHeartbeat(heartbeat).withFinished(finished).withCreatedBy("joe01doe").withCreated(heartbeat);
	}
}
