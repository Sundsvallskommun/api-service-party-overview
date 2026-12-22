package se.sundsvall.partyoverview.service.search;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.api.model.ReindexJob;
import se.sundsvall.partyoverview.integration.db.SearchReindexJobRepository;
import se.sundsvall.partyoverview.integration.db.SearchReindexJobRepository.JobId;
import se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus;
import se.sundsvall.partyoverview.integration.db.model.SearchReindexJobEntity;
import se.sundsvall.partyoverview.integration.db.transaction.DeadlockRetry;
import se.sundsvall.partyoverview.service.configuration.SearchProperties;

import static java.time.temporal.ChronoUnit.MILLIS;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.RUNNING;

/**
 * Saves and reads the reindexing jobs in {@code search_reindex_job} (§6.2). A running job whose heartbeat is older than
 * {@code search.reindex.lock-at-most-for} is shown as {@code INTERRUPTED}.
 */
@Component
public class ReindexJobStore {

	private static final int KEPT_JOBS = 10;
	static final String JOB_NOT_FOUND = "The reindexing job was not found";

	private static final Logger LOG = LoggerFactory.getLogger(ReindexJobStore.class);

	private final SearchReindexJobRepository searchReindexJobRepository;
	private final DeadlockRetry deadlockRetry;
	private final Duration lockAtMostFor;
	private final Clock clock;

	public ReindexJobStore(final SearchReindexJobRepository searchReindexJobRepository, final DeadlockRetry deadlockRetry, final SearchProperties searchProperties, final Clock clock) {
		this.searchReindexJobRepository = searchReindexJobRepository;
		this.deadlockRetry = deadlockRetry;
		this.lockAtMostFor = searchProperties.reindex().lockAtMostFor();
		this.clock = clock;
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

	/**
	 * @return true if a job is running, with a heartbeat that is not too old
	 */
	boolean isRunning() {
		return searchReindexJobRepository.existsByStatusAndHeartbeatAfter(RUNNING, heartbeatLimit());
	}

	/**
	 * Saves a new running job. The jobs that are saved as running are first saved as interrupted, since the caller's lock
	 * shows that they are not running, and the ended jobs except the {@value #KEPT_JOBS} latest are deleted. The caller
	 * must hold the lock {@value SearchIndexRelay#LOCK_NAME}.
	 *
	 * @param  createdBy the caller, from X-Sent-By
	 * @return           the job
	 */
	ReindexJob create(final String createdBy) {
		return toReindexJob(deadlockRetry.execute(() -> {
			final var now = now();
			searchReindexJobRepository.interruptRunning(now);
			final var ended = searchReindexJobRepository.findIdsByStatusNotOrderByCreatedDescIdDesc(RUNNING).stream().map(JobId::getId).toList();
			if (ended.size() > KEPT_JOBS) {
				searchReindexJobRepository.deleteAllByIdInBatch(ended.subList(KEPT_JOBS, ended.size()));
			}
			return searchReindexJobRepository.saveAndFlush(SearchReindexJobEntity.create()
				.withStatus(RUNNING)
				.withHeartbeat(now)
				.withCreatedBy(createdBy));
		}));
	}

	/**
	 * Writes the heartbeat of a running job. Never throws, since an exception would stop the scheduled heartbeats for good.
	 *
	 * @param jobId the job's id
	 */
	void beat(final String jobId) {
		try {
			deadlockRetry.execute(() -> searchReindexJobRepository.beat(jobId, now()));
		} catch (final RuntimeException e) {
			LOG.warn("The heartbeat of reindexing job {} could not be written ({})", jobId, e.getClass().getSimpleName());
		}
	}

	/**
	 * Ends a job. A failure to save it is logged and not thrown.
	 *
	 * @param jobId           the job's id
	 * @param status          how the job ended
	 * @param failedCustomers the number of customers that could not be indexed
	 */
	void finish(final String jobId, final ReindexJobStatus status, final long failedCustomers) {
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

	private ReindexJob toReindexJob(final SearchReindexJobEntity entity) {
		final var heartbeatLimit = heartbeatLimit();
		return ReindexJob.create()
			.withId(entity.getId())
			.withStatus(entity.statusAt(heartbeatLimit).name())
			.withCreated(entity.getCreated())
			.withCreatedBy(entity.getCreatedBy())
			.withFinished(entity.endedAt(heartbeatLimit));
	}

	private OffsetDateTime heartbeatLimit() {
		return now().minus(lockAtMostFor);
	}

	private OffsetDateTime now() {
		return OffsetDateTime.now(clock).truncatedTo(MILLIS);
	}
}
