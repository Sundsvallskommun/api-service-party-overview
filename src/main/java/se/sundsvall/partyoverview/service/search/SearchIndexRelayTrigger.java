package se.sundsvall.partyoverview.service.search;

import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Runs the relay of the search index right after a transaction that marked customers has committed (§6.2).
 * <p>
 * The run is made on a thread of its own, so that the committing thread does not wait for OpenSearch. One run can wait
 * while another goes on, and a commit that comes while one is waiting adds nothing, since the waiting run reads the
 * queue when it starts. A run is skipped when another pod, the scheduled run or the reindexing holds the lock, and
 * while a run in this pod has stopped for an outage less than {@code search.relay.pause-after-outage} ago; the
 * scheduled run then takes care of the rest.
 */
@Component
public class SearchIndexRelayTrigger {

	private static final long SECONDS_TO_STOP = 10;

	private static final Logger LOG = LoggerFactory.getLogger(SearchIndexRelayTrigger.class);

	private final SearchIndexRelay searchIndexRelay;
	private final SearchAvailability searchAvailability;
	private final LockProvider lockProvider;
	private final Duration lockAtMostFor;
	private final ExecutorService executor = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(1),
		Thread.ofVirtual().name(SearchIndexRelay.LOCK_NAME + "-after-commit").factory(), new ThreadPoolExecutor.DiscardPolicy());

	public SearchIndexRelayTrigger(final SearchIndexRelay searchIndexRelay, final SearchAvailability searchAvailability, final LockProvider lockProvider,
		@Value("${scheduler.search-index-relay.shedlock-lock-at-most-for}") final Duration lockAtMostFor) {
		this.searchIndexRelay = searchIndexRelay;
		this.searchAvailability = searchAvailability;
		this.lockProvider = lockProvider;
		this.lockAtMostFor = lockAtMostFor;
	}

	/**
	 * Starts a run of the relay on a thread of its own, unless one is already waiting. Never throws, since it is called
	 * after a transaction has committed.
	 */
	public void runAfterCommit() {
		if (searchAvailability.isEnabled()) {
			executor.execute(this::runWithLock);
		}
	}

	void runWithLock() {
		if (searchIndexRelay.isPausedAfterOutage()) {
			return;
		}
		try {
			lockProvider.lock(new LockConfiguration(Instant.now(), SearchIndexRelay.LOCK_NAME, lockAtMostFor, Duration.ZERO))
				.ifPresent(lock -> {
					try {
						searchIndexRelay.run();
					} finally {
						unlock(lock);
					}
				});
		} catch (final RuntimeException e) {
			LOG.error("The relay failed after a commit, and the scheduled run tries again", e);
		}
	}

	/**
	 * Releases the lock with the interrupt cleared, since a virtual thread that is interrupted gets its database socket
	 * closed, and restores the interrupt afterwards.
	 */
	private static void unlock(final SimpleLock lock) {
		final var interrupted = Thread.interrupted();
		try {
			lock.unlock();
		} finally {
			if (interrupted) {
				Thread.currentThread().interrupt();
			}
		}
	}

	/**
	 * Interrupts a running relay, which stops before its next write, and waits up to {@value #SECONDS_TO_STOP} seconds for
	 * it to release the lock while the database can still be used. A relay that has not stopped by then leaves the lock to
	 * expire by itself.
	 */
	@PreDestroy
	void shutdown() {
		executor.shutdownNow();
		try {
			if (!executor.awaitTermination(SECONDS_TO_STOP, TimeUnit.SECONDS)) {
				LOG.warn("The relay did not stop within {} seconds, and its lock expires by itself", SECONDS_TO_STOP);
			}
		} catch (final InterruptedException _) {
			Thread.currentThread().interrupt();
		}
	}
}
