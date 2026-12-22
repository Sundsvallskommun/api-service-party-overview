package se.sundsvall.partyoverview.scheduler;

import org.springframework.stereotype.Component;
import se.sundsvall.dept44.scheduling.Dept44Scheduled;
import se.sundsvall.dept44.scheduling.health.Dept44HealthUtility;
import se.sundsvall.partyoverview.service.search.SearchIndexRelay;

/**
 * Runs the relay of the search index on a schedule, as a safety net for the marks whose run after commit was skipped
 * (§6.2). It shares its ShedLock lock with those runs and with the reindexing. A run that stops because OpenSearch or
 * the
 * database cannot be used makes the job's health RESTRICTED until a later run in the same pod does not.
 */
@Component
public class SearchIndexRelayScheduler {

	private final SearchIndexRelay searchIndexRelay;
	private final Dept44HealthUtility dept44HealthUtility;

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
		// Set here and not by an exception, which dept44 would log with its stack trace every ten seconds of an outage
		searchIndexRelay.run()
			.ifPresent(reason -> dept44HealthUtility.setHealthIndicatorUnhealthy(SearchIndexRelay.LOCK_NAME, "The relay stopped, and the queue is left as it is: " + reason));
	}
}
