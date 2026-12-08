package se.sundsvall.partyoverview;

import org.springframework.scheduling.annotation.EnableScheduling;
import se.sundsvall.dept44.ServiceApplication;

import static org.springframework.boot.SpringApplication.run;

@ServiceApplication
// Spring Boot creates its scheduler pool, sized by spring.task.scheduling.pool.size, only when the application enables scheduling
@EnableScheduling
public class Application {
	public static void main(final String... args) {
		run(Application.class, args);
	}
}
