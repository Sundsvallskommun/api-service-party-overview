package se.sundsvall.partyoverview.scheduler;

import org.springframework.stereotype.Component;
import se.sundsvall.dept44.scheduling.Dept44Scheduled;
import se.sundsvall.partyoverview.service.search.SearchIndexRelay;

/**
 * Runs the relay of the search index on a schedule, as a safety net for the marks whose run after commit was skipped
 * (§6.2). It shares its ShedLock lock with those runs and with the reindexing.
 */
@Component
public class SearchIndexRelayScheduler {

	private final SearchIndexRelay searchIndexRelay;

	SearchIndexRelayScheduler(final SearchIndexRelay searchIndexRelay) {
		this.searchIndexRelay = searchIndexRelay;
	}

	@Dept44Scheduled(
		cron = "${scheduler.search-index-relay.cron}",
		name = SearchIndexRelay.LOCK_NAME,
		lockAtMostFor = "${scheduler.search-index-relay.shedlock-lock-at-most-for}",
		maximumExecutionTime = "${scheduler.search-index-relay.maximum-execution-time}")
	public void relay() {
		searchIndexRelay.run();
	}
}
