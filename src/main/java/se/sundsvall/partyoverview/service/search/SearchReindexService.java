package se.sundsvall.partyoverview.service.search;

import jakarta.annotation.PreDestroy;
import jakarta.persistence.EntityManagerFactory;
import java.time.Clock;
import java.time.Duration;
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
import se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus;
import se.sundsvall.partyoverview.integration.db.transaction.DeadlockRetry;
import se.sundsvall.partyoverview.service.configuration.SearchProperties;
import se.sundsvall.partyoverview.service.util.InterruptUtil;
import se.sundsvall.partyoverview.service.util.SearchFailureUtil;

import static org.springframework.http.HttpStatus.CONFLICT;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.COMPLETED;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.FAILED;

/**
 * Rebuilds the search index from the database with MassIndexer, as jobs that {@link ReindexJobStore} saves (§6.2).
 * <p>
 * A job takes the relay's ShedLock lock, so that the relay pauses while the index is rebuilt. The lock is extended by
 * {@link KeepAliveLockProvider} while the job runs, and released {@code search.reindex.lock-at-most-for} after its pod
 * has died. A running job writes its heartbeat {@value #HEARTBEATS_PER_LOCK_PERIOD} times in that time.
 */
@Service
public class SearchReindexService {

	private static final int HEARTBEATS_PER_LOCK_PERIOD = 5;
	static final int LOCK_ATTEMPTS = 50;
	private static final Duration PAUSE_BETWEEN_LOCK_ATTEMPTS = Duration.ofMillis(100);
	static final int QUEUE_DELETE_BATCH_SIZE = 1_000;
	static final int THREADS_TO_LOAD_OBJECTS = 4;
	static final String JOB_RUNNING = "A reindexing is already running";
	static final String RELAY_RUNNING = "The relay is writing to the search index. Try again in a while";

	private static final Logger LOG = LoggerFactory.getLogger(SearchReindexService.class);

	private final EntityManagerFactory entityManagerFactory;
	private final SearchAvailability searchAvailability;
	private final ReindexJobStore reindexJobStore;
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
		final ReindexJobStore reindexJobStore, final SearchIndexQueueRepository searchIndexQueueRepository, final DeadlockRetry deadlockRetry,
		final SearchProperties searchProperties, final Clock clock) {
		this(entityManagerFactory, lockProvider, searchAvailability, reindexJobStore, searchIndexQueueRepository, deadlockRetry, searchProperties, clock,
			PAUSE_BETWEEN_LOCK_ATTEMPTS);
	}

	SearchReindexService(final EntityManagerFactory entityManagerFactory, final LockProvider lockProvider, final SearchAvailability searchAvailability,
		final ReindexJobStore reindexJobStore, final SearchIndexQueueRepository searchIndexQueueRepository, final DeadlockRetry deadlockRetry,
		final SearchProperties searchProperties, final Clock clock, final Duration pauseBetweenLockAttempts) {
		if (!(lockProvider instanceof final ExtensibleLockProvider extensibleLockProvider)) {
			throw new IllegalStateException("The reindexing needs a lock provider that can extend its locks");
		}
		this.entityManagerFactory = entityManagerFactory;
		this.searchAvailability = searchAvailability;
		this.reindexJobStore = reindexJobStore;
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
	 * Starts a job that rebuilds the search index, after the lock has been taken and the job has been saved as running, as
	 * {@link ReindexJobStore#create} describes.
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
			final var job = reindexJobStore.create(createdBy);
			LOG.info("Reindexing job {} started", job.getId());
			Thread.ofVirtual().name("search-reindex").start(() -> run(job.getId(), lock));
			return job;
		} catch (final RuntimeException e) {
			lock.unlock();
			throw e;
		}
	}

	/**
	 * @return all jobs, the latest first
	 */
	public List<ReindexJob> getJobs() {
		return reindexJobStore.getJobs();
	}

	/**
	 * @param  jobId            the job's id
	 * @return                  the job
	 * @throws ThrowableProblem 404 if there is no such job
	 */
	public ReindexJob getJob(final String jobId) {
		return reindexJobStore.getJob(jobId);
	}

	private SimpleLock lock() {
		if (reindexJobStore.isRunning()) {
			throw Problem.valueOf(CONFLICT, JOB_RUNNING);
		}
		for (var attempt = 1;; attempt++) {
			final var lock = keepAliveLockProvider.lock(new LockConfiguration(clock.instant(), SearchIndexRelay.LOCK_NAME, lockAtMostFor, Duration.ZERO));
			if (lock.isPresent()) {
				return lock.get();
			}
			if (attempt == LOCK_ATTEMPTS || !InterruptUtil.pause(pauseBetweenLockAttempts)) {
				throw Problem.valueOf(CONFLICT, RELAY_RUNNING);
			}
		}
	}

	/**
	 * Rebuilds the index, ends the job and releases the lock. The relay then takes the rows that were added to the queue
	 * while the job ran. The failure handler stops MassIndexer by interrupting this thread.
	 */
	void run(final String jobId, final SimpleLock lock) {
		final var failureHandler = new ReindexFailureHandler(this::markFailed, Thread.currentThread()::interrupt);
		var status = FAILED;
		try {
			status = rebuildWithHeartbeat(jobId, failureHandler);
		} finally {
			failureHandler.close();
			// MassIndexer can return with the interrupt set
			final var endStatus = status;
			InterruptUtil.runWithoutInterrupt(() -> {
				reindexJobStore.finish(jobId, endStatus, failureHandler.failedCustomers());
				unlock(lock);
			});
		}
	}

	/**
	 * @return {@code COMPLETED}, also when some customers could not be indexed, or {@code FAILED}
	 */
	private ReindexJobStatus rebuildWithHeartbeat(final String jobId, final ReindexFailureHandler failureHandler) {
		ScheduledFuture<?> heartbeat = null;
		try {
			heartbeat = scheduler.scheduleAtFixedRate(() -> reindexJobStore.beat(jobId), heartbeatInterval.toMillis(), heartbeatInterval.toMillis(), TimeUnit.MILLISECONDS);
			rebuild(failureHandler);
			return failureHandler.failed() ? FAILED : COMPLETED;
		} catch (final InterruptedException _) {
			Thread.currentThread().interrupt();
			if (!failureHandler.failed()) {
				LOG.warn("Reindexing job {} was interrupted", jobId);
			}
			return FAILED;
		} catch (final RuntimeException e) {
			// MassIndexer ends with an exception when customers could not be indexed, which the failure handler has put in the
			// queue
			if (!failureHandler.failed() && failureHandler.failedCustomers() > 0) {
				return COMPLETED;
			}
			LOG.error("Reindexing job {} failed ({})", jobId, SearchFailureUtil.describe(e));
			return FAILED;
		} finally {
			if (heartbeat != null) {
				heartbeat.cancel(false);
			}
		}
	}

	/**
	 * Drops and creates the index, deletes the queue and indexes every customer. The index is dropped first, so that the
	 * queue is kept when OpenSearch cannot be used, and the queue is deleted before MassIndexer reads any customer.
	 */
	private void rebuild(final ReindexFailureHandler failureHandler) throws InterruptedException {
		final var scope = Search.mapping(entityManagerFactory).scope(CustomerEntity.class);
		scope.schemaManager().dropAndCreate();
		deleteQueue();
		scope.massIndexer()
			.threadsToLoadObjects(THREADS_TO_LOAD_OBJECTS)
			.failureHandler(failureHandler)
			.startAndWait();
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

	private static void unlock(final SimpleLock lock) {
		try {
			lock.unlock();
		} catch (final RuntimeException e) {
			LOG.warn("The lock of the reindexing could not be released, and expires by itself ({})", e.getClass().getSimpleName());
		}
	}

	@PreDestroy
	void shutdown() {
		scheduler.shutdownNow();
	}
}
