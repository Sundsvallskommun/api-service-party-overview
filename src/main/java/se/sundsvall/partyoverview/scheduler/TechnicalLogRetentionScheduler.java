package se.sundsvall.partyoverview.scheduler;

import org.springframework.stereotype.Component;
import se.sundsvall.dept44.scheduling.Dept44Scheduled;
import se.sundsvall.partyoverview.service.technicallog.TechnicalLogService;

/**
 * Deletes the rows in the technical log that are older than {@code technical-log.retention}, every night (§8.2).
 * ShedLock lets only one pod run it at a time.
 */
@Component
public class TechnicalLogRetentionScheduler {

	private static final String NAME = "technical-log-retention";

	private final TechnicalLogService technicalLogService;

	TechnicalLogRetentionScheduler(final TechnicalLogService technicalLogService) {
		this.technicalLogService = technicalLogService;
	}

	@Dept44Scheduled(
		cron = "${scheduler.technical-log-retention.cron}",
		name = NAME,
		lockAtMostFor = "${scheduler.technical-log-retention.shedlock-lock-at-most-for}",
		maximumExecutionTime = "${scheduler.technical-log-retention.maximum-execution-time}")
	public void purge() {
		technicalLogService.purge();
	}
}
