package se.sundsvall.partyoverview.scheduler;

import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.scheduling.support.CronExpression;
import se.sundsvall.partyoverview.service.protection.ProtectionRefreshService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ProtectionRefreshSchedulerTest {

	private static final ZoneId STOCKHOLM = ZoneId.of("Europe/Stockholm");

	@Mock
	private ProtectionRefreshService protectionRefreshServiceMock;

	@InjectMocks
	private ProtectionRefreshScheduler scheduler;

	@Test
	void refreshRunsTheNightlyCheck() {
		scheduler.refresh();

		verify(protectionRefreshServiceMock).refresh();
	}

	/**
	 * Goes through a year that has both the night summer time starts and the night it ends.
	 */
	@Test
	void atMost25HoursPassBetweenTwoStarts() {
		final var cron = CronExpression.parse(applicationYml("scheduler.protection-refresh.cron"));
		final var starts = new ArrayList<ZonedDateTime>();
		var start = cron.next(ZonedDateTime.of(2026, 1, 1, 0, 0, 0, 0, STOCKHOLM));
		while (start.getYear() == 2026) {
			starts.add(start);
			start = cron.next(start);
		}

		assertThat(starts).hasSize(365);
		for (var i = 1; i < starts.size(); i++) {
			assertThat(Duration.between(starts.get(i - 1), starts.get(i))).as("after %s", starts.get(i - 1)).isLessThanOrEqualTo(Duration.ofHours(25));
		}
	}

	@Test
	void theLockIsHeldAsLongAsTheJobMayRun() {
		assertThat(Duration.parse(applicationYml("scheduler.protection-refresh.shedlock-lock-at-most-for")))
			.isEqualTo(Duration.parse(applicationYml("scheduler.protection-refresh.maximum-execution-time")))
			.isLessThan(Duration.ofHours(24));
	}

	private static String applicationYml(final String key) {
		final var yaml = new YamlPropertiesFactoryBean();
		yaml.setResources(new ClassPathResource("application.yml"));
		return yaml.getObject().getProperty(key);
	}
}
