package se.sundsvall.partyoverview.scheduler;

import org.springframework.stereotype.Component;
import se.sundsvall.dept44.scheduling.Dept44Scheduled;
import se.sundsvall.partyoverview.service.protection.ProtectionRefreshService;

/**
 * Runs the nightly check of protected identity (§5.4). ShedLock lets only one pod run it at a time.
 */
@Component
public class ProtectionRefreshScheduler {

	private static final String NAME = "protection-refresh";

	private final ProtectionRefreshService protectionRefreshService;

	ProtectionRefreshScheduler(final ProtectionRefreshService protectionRefreshService) {
		this.protectionRefreshService = protectionRefreshService;
	}

	@Dept44Scheduled(
		cron = "${scheduler.protection-refresh.cron}",
		name = NAME,
		lockAtMostFor = "${scheduler.protection-refresh.shedlock-lock-at-most-for}",
		maximumExecutionTime = "${scheduler.protection-refresh.maximum-execution-time}")
	public void refresh() {
		protectionRefreshService.refresh();
	}
}
