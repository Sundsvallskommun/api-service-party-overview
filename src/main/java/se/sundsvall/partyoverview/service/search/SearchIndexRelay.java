package se.sundsvall.partyoverview.service.search;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository;
import se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository.QueuedCustomer;
import se.sundsvall.partyoverview.integration.db.transaction.DeadlockRetry;
import se.sundsvall.partyoverview.service.configuration.SearchProperties;
import se.sundsvall.partyoverview.service.search.exception.SearchIndexOutageException;
import se.sundsvall.partyoverview.service.search.exception.SearchIndexRejectedException;

import static se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository.MAX_ATTEMPTS;

/**
 * Writes the customers in {@code search_index_queue} to the search index, and removes their rows (§6.2).
 * <p>
 * The prioritized rows are taken before the others, and the oldest first in both. A row is deleted after its customer
 * has been written, unless the customer has been marked again since the row was read. When OpenSearch or the database
 * cannot be used, the run stops and the rows are left as they are. When a batch fails for another reason, its rows are
 * written one by one, and a row that fails on its own gets one more attempt counted. A row with
 * {@value SearchIndexQueueRepository#MAX_ATTEMPTS} attempts is left alone until the customer is marked again.
 * <p>
 * A run that stops because OpenSearch or the database cannot be used pauses the runs after commit in this pod for
 * {@code search.relay.pause-after-outage}, so that only the scheduled run tries again until then. The log gets one row
 * when such an outage starts and one when it is over.
 */
@Component
public class SearchIndexRelay {

	/** The ShedLock lock that the relay's runs and the reindexing share, so that only one of them writes at a time. */
	public static final String LOCK_NAME = "search-index-relay";

	private static final Logger LOG = LoggerFactory.getLogger(SearchIndexRelay.class);

	private final SearchIndexQueueRepository searchIndexQueueRepository;
	private final SearchIndexWriter searchIndexWriter;
	private final SearchAvailability searchAvailability;
	private final DeadlockRetry deadlockRetry;
	private final SearchProperties searchProperties;
	private final Clock clock;
	private volatile Instant pausedUntil = Instant.MIN;
	private volatile boolean outage;

	/**
	 * @param  lockAtMostFor         how long the relay's lock lasts
	 * @throws IllegalStateException if {@code search.relay.maximum-run-time} is not shorter than the lock, since the
	 *                               difference is the time that the last batch has to be written while the lock is held
	 */
	public SearchIndexRelay(final SearchIndexQueueRepository searchIndexQueueRepository, final SearchIndexWriter searchIndexWriter, final SearchAvailability searchAvailability,
		final DeadlockRetry deadlockRetry, final SearchProperties searchProperties, final Clock clock,
		@Value("${scheduler.search-index-relay.shedlock-lock-at-most-for}") final Duration lockAtMostFor) {
		if (searchProperties.relay().maximumRunTime().compareTo(lockAtMostFor) >= 0) {
			throw new IllegalStateException("search.relay.maximum-run-time must be shorter than scheduler.search-index-relay.shedlock-lock-at-most-for");
		}
		this.searchIndexQueueRepository = searchIndexQueueRepository;
		this.searchIndexWriter = searchIndexWriter;
		this.searchAvailability = searchAvailability;
		this.deadlockRetry = deadlockRetry;
		this.searchProperties = searchProperties;
		this.clock = clock;
	}

	/**
	 * Writes batches of the queue until it is empty, a batch has a row that failed, OpenSearch or the database cannot be
	 * used, the run has gone on for {@code search.relay.maximum-run-time}, or the thread is interrupted, which is checked
	 * between the writes. Does nothing when the search is turned off. The caller must hold the lock {@value #LOCK_NAME}.
	 *
	 * @return                  what stopped the run when OpenSearch or the database could not be used while a batch was
	 *                          written, or empty when the run ended in another way
	 * @throws RuntimeException if the queue cannot be read or its rows changed, which pauses the runs after commit as an
	 *                          outage does
	 */
	public Optional<String> run() {
		if (!searchAvailability.isEnabled()) {
			return Optional.empty();
		}
		try {
			relayBatches();
			logEndOfOutage();
			return Optional.empty();
		} catch (final SearchIndexOutageException e) {
			pause();
			logOutage(e.getMessage());
			return Optional.of(e.getMessage());
		} catch (final RuntimeException e) {
			pause();
			throw e;
		}
	}

	/**
	 * @return true if a run in this pod stopped because OpenSearch or the database could not be used less than
	 *         {@code search.relay.pause-after-outage} ago
	 */
	public boolean isPausedAfterOutage() {
		return clock.instant().isBefore(pausedUntil);
	}

	private void relayBatches() {
		final var deadline = clock.instant().plus(searchProperties.relay().maximumRunTime());
		final var batchSize = searchProperties.relay().batchSize();
		while (canGoOn(deadline)) {
			final var batch = nextBatch(batchSize);
			if (batch.isEmpty() || !relay(batch, deadline) || batch.size() < batchSize) {
				return;
			}
		}
		if (Thread.currentThread().isInterrupted()) {
			LOG.info("The relay stopped when interrupted, and the queue may have rows left");
		} else {
			LOG.info("The relay stopped after {}, and the queue may have rows left", searchProperties.relay().maximumRunTime());
		}
	}

	/**
	 * Warns when an outage starts. The runs that stop during it are only logged on debug, since the relay tries again every
	 * ten seconds.
	 */
	private void logOutage(final String reason) {
		if (outage) {
			LOG.debug("The relay stopped again, and the queue is left as it is: {}", reason);
			return;
		}
		outage = true;
		LOG.warn("The relay stopped, and the queue is left as it is until it can be written: {}", reason);
	}

	private void logEndOfOutage() {
		// An interrupted run may have ended before it wrote anything, so it does not show that the outage is over
		if (outage && !Thread.currentThread().isInterrupted()) {
			outage = false;
			LOG.info("The relay can write to the search index again");
		}
	}

	private void pause() {
		pausedUntil = clock.instant().plus(searchProperties.relay().pauseAfterOutage());
	}

	private boolean canGoOn(final Instant deadline) {
		return clock.instant().isBefore(deadline) && !Thread.currentThread().isInterrupted();
	}

	private List<QueuedCustomer> nextBatch(final int batchSize) {
		final var batch = new ArrayList<>(searchIndexQueueRepository.findByPrioritizedAndAttemptsLessThanOrderByCreated(true, MAX_ATTEMPTS, Limit.of(batchSize)));
		if (batch.size() < batchSize) {
			batch.addAll(searchIndexQueueRepository.findByPrioritizedAndAttemptsLessThanOrderByCreated(false, MAX_ATTEMPTS, Limit.of(batchSize - batch.size())));
		}
		return batch;
	}

	/**
	 * @return true if every row of the batch was written, and false if the run is to stop
	 */
	private boolean relay(final List<QueuedCustomer> batch, final Instant deadline) {
		try {
			searchIndexWriter.write(batch.stream().map(QueuedCustomer::getCustomerId).toList());
			delete(batch);
			LOG.debug("Wrote {} customers to the search index", batch.size());
			return true;
		} catch (final SearchIndexRejectedException _) {
			relayOneByOne(batch, deadline);
			return false;
		}
	}

	private void relayOneByOne(final List<QueuedCustomer> batch, final Instant deadline) {
		for (final var row : batch) {
			if (!canGoOn(deadline)) {
				return;
			}
			try {
				searchIndexWriter.write(List.of(row.getCustomerId()));
				delete(List.of(row));
			} catch (final SearchIndexRejectedException e) {
				LOG.warn("Customer {} could not be written to the search index: {}", row.getCustomerId(), e.getMessage());
				deadlockRetry.execute(() -> searchIndexQueueRepository.incrementAttempts(row.getCustomerId(), row.getVersion()));
			}
		}
	}

	/**
	 * Deletes the rows in the order of the customers' ids, as the marks lock them, so that the two never wait for each
	 * other in a circle.
	 */
	private void delete(final List<QueuedCustomer> rows) {
		final var sorted = rows.stream().sorted(Comparator.comparing(QueuedCustomer::getCustomerId)).toList();
		deadlockRetry.execute(() -> {
			sorted.forEach(row -> searchIndexQueueRepository.deleteByCustomerIdAndVersion(row.getCustomerId(), row.getVersion()));
			return null;
		});
	}
}
