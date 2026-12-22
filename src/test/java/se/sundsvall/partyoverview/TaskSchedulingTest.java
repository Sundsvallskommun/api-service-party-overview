package se.sundsvall.partyoverview;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.task.TaskSchedulingAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import se.sundsvall.dept44.scheduling.Dept44SchedulerAspect;

import static java.util.concurrent.TimeUnit.HOURS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies that the scheduling pool size in application.yml lets one scheduled job run while another is in progress,
 * and
 * that dept44's rows for every run are left out of the log.
 * <p>
 * {@code TwoJobs} enables scheduling with {@code @EnableScheduling}, the same way {@link Application} does.
 * {@code ApplicationIT} checks that the real application has the pool.
 */
class TaskSchedulingTest {

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
		// The junit profile replaces the default profile, so a local application-default.yml is not read
		.withPropertyValues("spring.profiles.active=junit")
		.withInitializer(new ConfigDataApplicationContextInitializer())
		.withConfiguration(AutoConfigurations.of(TaskSchedulingAutoConfiguration.class))
		.withUserConfiguration(TwoJobs.class);

	@Test
	void runsOneJobWhileTheOtherIsInProgress() {
		runner.run(context -> {
			final var jobs = context.getBean(TwoJobs.class);

			assertThat(jobs.firstDone.await(5, SECONDS)).isTrue();
			assertThat(jobs.ranTogether).isTrue();
		});
	}

	@Test
	void leavesOutTheRowsThatEveryRunLogs() {
		runner.run(context -> assertThat(context.getEnvironment().getProperty("logging.level." + Dept44SchedulerAspect.class.getName())).isEqualTo("WARN"));
	}

	@EnableScheduling
	static class TwoJobs {

		final AtomicBoolean firstRunning = new AtomicBoolean();
		final CountDownLatch secondSawFirst = new CountDownLatch(1);
		final CountDownLatch firstDone = new CountDownLatch(1);
		volatile boolean ranTogether;

		@Scheduled(fixedDelay = 1, timeUnit = HOURS)
		void first() throws InterruptedException {
			firstRunning.set(true);
			ranTogether = secondSawFirst.await(2, SECONDS);
			firstRunning.set(false);
			firstDone.countDown();
		}

		@Scheduled(fixedDelay = 50)
		void second() {
			if (firstRunning.get()) {
				secondSawFirst.countDown();
			}
		}
	}
}
