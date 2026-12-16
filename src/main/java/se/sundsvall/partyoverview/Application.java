package se.sundsvall.partyoverview;

import java.time.Clock;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;
import se.sundsvall.dept44.ServiceApplication;

import static org.springframework.boot.SpringApplication.run;

@ServiceApplication
@EnableFeignClients
@EnableScheduling
public class Application {
	public static void main(final String... args) {
		run(Application.class, args);
	}

	/**
	 * @return the clock in the system's zone, which code whose outcome depends on the date, such as the purge of the
	 *         technical log, reads the current time from
	 */
	@Bean
	Clock clock() {
		return Clock.systemDefaultZone();
	}
}
