package se.sundsvall.partyoverview.scheduler;

import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;
import se.sundsvall.dept44.scheduling.Dept44Scheduled;
import se.sundsvall.dept44.scheduling.health.Dept44HealthUtility;
import se.sundsvall.partyoverview.service.search.SearchIndexRelay;

/**
 * Runs the relay of the search index on a schedule, as a safety net for the marks whose run after commit was skipped
 * (§6.2). It shares its ShedLock lock with those runs and with the reindexing. When three
 * runs in a row in this pod have stopped because OpenSearch or the database cannot be used, the job's health is
 * RESTRICTED until a later run in the pod does not stop for that.
 */
@Component
public class SearchIndexRelayScheduler {

	private static final int STOPPED_RUNS_BEFORE_ALARM = 3;

	private final SearchIndexRelay searchIndexRelay;
	private final Dept44HealthUtility dept44HealthUtility;
	private final AtomicInteger stoppedRuns = new AtomicInteger();

	SearchIndexRelayScheduler(final SearchIndexRelay searchIndexRelay, final Dept44HealthUtility dept44HealthUtility) {
		this.searchIndexRelay = searchIndexRelay;
		this.dept44HealthUtility = dept44HealthUtility;
	}

	@Dept44Scheduled(
		cron = "${scheduler.search-index-relay.cron}",
		name = SearchIndexRelay.LOCK_NAME,
		lockAtMostFor = "${scheduler.search-index-relay.shedlock-lock-at-most-for}",
		maximumExecutionTime = "${scheduler.search-index-relay.maximum-execution-time}")
	public void relay() {
		searchIndexRelay.run().ifPresentOrElse(this::stopped, () -> stoppedRuns.set(0));
	}

	/**
	 * Sets the health here and not by an exception, which dept44 would log with its stack trace every ten seconds of an
	 * outage.
	 */
	private void stopped(final String reason) {
		if (stoppedRuns.incrementAndGet() >= STOPPED_RUNS_BEFORE_ALARM) {
			dept44HealthUtility.setHealthIndicatorUnhealthy(SearchIndexRelay.LOCK_NAME, "The relay stopped, and the queue is left as it is: " + reason);
		}
	}
}
