package se.sundsvall.partyoverview.service.search;

import jakarta.annotation.PreDestroy;
import jakarta.persistence.EntityManagerFactory;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import net.javacrumbs.shedlock.core.ExtensibleLockProvider;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import net.javacrumbs.shedlock.support.KeepAliveLockProvider;
import org.hibernate.search.mapper.orm.Search;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.api.model.ReindexJob;
import se.sundsvall.partyoverview.integration.db.DeadlockRetry;
import se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository;
import se.sundsvall.partyoverview.integration.db.SearchReindexJobRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus;
import se.sundsvall.partyoverview.integration.db.model.SearchReindexJobEntity;

import static java.time.temporal.ChronoUnit.MILLIS;
import static org.springframework.http.HttpStatus.CONFLICT;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.COMPLETED;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.FAILED;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.RUNNING;

/**
 * Rebuilds the search index from the database with MassIndexer, as jobs that are saved in {@code search_reindex_job}
 * (§6.2).
 * <p>
 * A job takes the relay's ShedLock lock, so that the relay pauses while the index is rebuilt. The lock is extended by
 * {@link KeepAliveLockProvider} while the job runs, and released {@code search.reindex.lock-at-most-for} after its pod
 * has died. A running job writes its heartbeat {@value #HEARTBEATS_PER_LOCK_PERIOD} times in that time, and a running
 * job whose heartbeat is older than that time is shown as {@code INTERRUPTED}.
 */
@Service
public class SearchReindexService {

	private static final int KEPT_JOBS = 10;
	private static final int HEARTBEATS_PER_LOCK_PERIOD = 5;
	static final int LOCK_ATTEMPTS = 50;
	private static final Duration PAUSE_BETWEEN_LOCK_ATTEMPTS = Duration.ofMillis(100);
	static final int QUEUE_DELETE_BATCH_SIZE = 1_000;
	static final int THREADS_TO_LOAD_OBJECTS = 4;
	static final String JOB_NOT_FOUND = "The reindexing job was not found";
	static final String JOB_RUNNING = "A reindexing is already running";
	static final String RELAY_RUNNING = "The relay is writing to the search index. Try again in a while";

	private static final Logger LOG = LoggerFactory.getLogger(SearchReindexService.class);

	private final EntityManagerFactory entityManagerFactory;
	private final SearchAvailability searchAvailability;
	private final SearchReindexJobRepository searchReindexJobRepository;
	private final SearchIndexQueueRepository searchIndexQueueRepository;
	private final DeadlockRetry deadlockRetry;
	private final Duration lockAtMostFor;
	private final Duration heartbeatInterval;
	private final Clock clock;
	private final Duration pauseBetweenLockAttempts;
	private final ScheduledExecutorService scheduler;
	private final LockProvider keepAliveLockProvider;

	@Autowired
	public SearchReindexService(final EntityManagerFactory entityManagerFactory, final LockProvider lockProvider, final SearchAvailability searchAvailability,
		final SearchReindexJobRepository searchReindexJobRepository, final SearchIndexQueueRepository searchIndexQueueRepository, final DeadlockRetry deadlockRetry,
		final SearchProperties searchProperties, final Clock clock) {
		this(entityManagerFactory, lockProvider, searchAvailability, searchReindexJobRepository, searchIndexQueueRepository, deadlockRetry, searchProperties, clock,
			PAUSE_BETWEEN_LOCK_ATTEMPTS);
	}

	SearchReindexService(final EntityManagerFactory entityManagerFactory, final LockProvider lockProvider, final SearchAvailability searchAvailability,
		final SearchReindexJobRepository searchReindexJobRepository, final SearchIndexQueueRepository searchIndexQueueRepository, final DeadlockRetry deadlockRetry,
		final SearchProperties searchProperties, final Clock clock, final Duration pauseBetweenLockAttempts) {
		if (!(lockProvider instanceof final ExtensibleLockProvider extensibleLockProvider)) {
			throw new IllegalStateException("The reindexing needs a lock provider that can extend its locks");
		}
		this.entityManagerFactory = entityManagerFactory;
		this.searchAvailability = searchAvailability;
		this.searchReindexJobRepository = searchReindexJobRepository;
		this.searchIndexQueueRepository = searchIndexQueueRepository;
		this.deadlockRetry = deadlockRetry;
		this.lockAtMostFor = searchProperties.reindex().lockAtMostFor();
		this.heartbeatInterval = lockAtMostFor.dividedBy(HEARTBEATS_PER_LOCK_PERIOD);
		this.clock = clock;
		this.pauseBetweenLockAttempts = pauseBetweenLockAttempts;
		this.scheduler = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("search-reindex-keep-alive").daemon().factory());
		this.keepAliveLockProvider = new KeepAliveLockProvider(extensibleLockProvider, scheduler);
	}

	/**
	 * Starts a job that rebuilds the search index, after the lock has been taken and the job has been saved as running.
	 * Before the job is saved, the running jobs are saved as interrupted, since the lock shows that they are not running,
	 * and the ended jobs except the {@value #KEPT_JOBS} latest are deleted.
	 *
	 * @param  createdBy        the caller, from X-Sent-By
	 * @return                  the job, which is running
	 * @throws ThrowableProblem 503 if the search is turned off, and 409 if a job runs or
	 *                          the relay does not release the lock within a few seconds
	 */
	public ReindexJob start(final String createdBy) {
		searchAvailability.verifyEnabled();
		final var lock = lock();
		try {
			final var job = deadlockRetry.execute(() -> createJob(createdBy));
			LOG.info("Reindexing job {} started", job.getId());
			Thread.ofVirtual().name("search-reindex").start(() -> run(job.getId(), lock));
			return toReindexJob(job);
		} catch (final RuntimeException e) {
			lock.unlock();
			throw e;
		}
	}

	/**
	 * @return all jobs, the latest first
	 */
	public List<ReindexJob> getJobs() {
		return searchReindexJobRepository.findAllByOrderByCreatedDescIdDesc().stream()
			.map(this::toReindexJob)
			.toList();
	}

	/**
	 * @param  jobId            the job's id
	 * @return                  the job
	 * @throws ThrowableProblem 404 if there is no such job
	 */
	public ReindexJob getJob(final String jobId) {
		return searchReindexJobRepository.findById(jobId)
			.map(this::toReindexJob)
			.orElseThrow(() -> Problem.notFound(JOB_NOT_FOUND));
	}

	private SimpleLock lock() {
		if (searchReindexJobRepository.existsByStatusAndHeartbeatAfter(RUNNING, now().minus(lockAtMostFor))) {
			throw Problem.valueOf(CONFLICT, JOB_RUNNING);
		}
		for (var attempt = 1;; attempt++) {
			final var lock = keepAliveLockProvider.lock(new LockConfiguration(clock.instant(), SearchIndexRelay.LOCK_NAME, lockAtMostFor, Duration.ZERO));
			if (lock.isPresent()) {
				return lock.get();
			}
			if (attempt == LOCK_ATTEMPTS || !pause()) {
				throw Problem.valueOf(CONFLICT, RELAY_RUNNING);
			}
		}
	}

	private boolean pause() {
		try {
			Thread.sleep(pauseBetweenLockAttempts);
			return true;
		} catch (final InterruptedException _) {
			Thread.currentThread().interrupt();
			return false;
		}
	}

	private SearchReindexJobEntity createJob(final String createdBy) {
		final var now = now();
		searchReindexJobRepository.interruptRunning(now);
		final var ended = searchReindexJobRepository.findIdsByStatusNotOrderByCreatedDesc(RUNNING);
		if (ended.size() > KEPT_JOBS) {
			searchReindexJobRepository.deleteAllByIdInBatch(ended.subList(KEPT_JOBS, ended.size()));
		}
		return searchReindexJobRepository.saveAndFlush(SearchReindexJobEntity.create()
			.withStatus(RUNNING)
			.withHeartbeat(now)
			.withCreatedBy(createdBy));
	}

	/**
	 * Drops and creates the index, deletes the queue, rebuilds the index and ends the job. The index is dropped first, so
	 * that the queue is kept when OpenSearch cannot be used, and the queue is deleted before MassIndexer reads any
	 * customer. The relay takes the rows that were added after the queue was deleted when the lock is released. The
	 * failure handler stops MassIndexer by interrupting this thread.
	 */
	void run(final String jobId, final SimpleLock lock) {
		final var jobThread = Thread.currentThread();
		final var failureHandler = new ReindexFailureHandler(this::markFailed, jobThread::interrupt);
		ScheduledFuture<?> heartbeat = null;
		var status = FAILED;
		try {
			heartbeat = scheduler.scheduleAtFixedRate(() -> beat(jobId), heartbeatInterval.toMillis(), heartbeatInterval.toMillis(), TimeUnit.MILLISECONDS);
			final var scope = Search.mapping(entityManagerFactory).scope(CustomerEntity.class);
			scope.schemaManager().dropAndCreate();
			deleteQueue();
			scope.massIndexer()
				.threadsToLoadObjects(THREADS_TO_LOAD_OBJECTS)
				.failureHandler(failureHandler)
				.startAndWait();
			status = failureHandler.failed() ? FAILED : COMPLETED;
		} catch (final InterruptedException _) {
			Thread.currentThread().interrupt();
			if (!failureHandler.failed()) {
				LOG.warn("Reindexing job {} was interrupted", jobId);
			}
		} catch (final RuntimeException e) {
			// MassIndexer ends with an exception when customers could not be indexed, which the failure handler has put in the
			// queue
			status = !failureHandler.failed() && failureHandler.failedCustomers() > 0 ? COMPLETED : FAILED;
			if (status == FAILED) {
				LOG.error("Reindexing job {} failed ({})", jobId, SearchFailures.describe(e));
			}
		} finally {
			if (heartbeat != null) {
				heartbeat.cancel(false);
			}
			failureHandler.close();
			// MassIndexer can return with the interrupt set. It is cleared while the job is saved and the lock released, since
			// a virtual thread that is interrupted gets its database socket closed
			final var interrupted = Thread.interrupted();
			try {
				finish(jobId, status, failureHandler.failedCustomers());
				unlock(lock);
			} finally {
				if (interrupted) {
					jobThread.interrupt();
				}
			}
		}
	}

	private void deleteQueue() {
		var deleted = 0L;
		int batch;
		do {
			batch = deadlockRetry.execute(() -> searchIndexQueueRepository.deleteSome(QUEUE_DELETE_BATCH_SIZE));
			deleted += batch;
		} while (batch == QUEUE_DELETE_BATCH_SIZE);
		LOG.info("Deleted {} rows of the search index queue before the reindexing", deleted);
	}

	private void markFailed(final String customerId) {
		deadlockRetry.execute(() -> {
			searchIndexQueueRepository.markFailed(customerId);
			return null;
		});
	}

	void beat(final String jobId) {
		try {
			deadlockRetry.execute(() -> searchReindexJobRepository.beat(jobId, now()));
		} catch (final RuntimeException e) {
			// Caught, since an exception would stop the heartbeats for good
			LOG.warn("The heartbeat of reindexing job {} could not be written ({})", jobId, e.getClass().getSimpleName());
		}
	}

	private void finish(final String jobId, final ReindexJobStatus status, final long failedCustomers) {
		try {
			if (deadlockRetry.execute(() -> searchReindexJobRepository.finish(jobId, status, now())) == 0) {
				LOG.warn("Reindexing job {} ended with {}, but had already been saved as interrupted", jobId, status);
			} else {
				LOG.info("Reindexing job {} ended with {}, and {} customers could not be indexed", jobId, status, failedCustomers);
			}
		} catch (final RuntimeException e) {
			LOG.error("Reindexing job {} ended with {}, but it could not be saved ({})", jobId, status, e.getClass().getSimpleName());
		}
	}

	private static void unlock(final SimpleLock lock) {
		try {
			lock.unlock();
		} catch (final RuntimeException e) {
			LOG.warn("The lock of the reindexing could not be released, and expires by itself ({})", e.getClass().getSimpleName());
		}
	}

	private ReindexJob toReindexJob(final SearchReindexJobEntity entity) {
		final var heartbeatLimit = now().minus(lockAtMostFor);
		return ReindexJob.create()
			.withId(entity.getId())
			.withStatus(entity.statusAt(heartbeatLimit).name())
			.withCreated(entity.getCreated())
			.withCreatedBy(entity.getCreatedBy())
			.withFinished(entity.endedAt(heartbeatLimit));
	}

	private OffsetDateTime now() {
		return OffsetDateTime.now(clock).truncatedTo(MILLIS);
	}

	@PreDestroy
	void shutdown() {
		scheduler.shutdownNow();
	}
}
