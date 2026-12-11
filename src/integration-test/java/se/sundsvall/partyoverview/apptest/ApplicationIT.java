package se.sundsvall.partyoverview.apptest;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import se.sundsvall.partyoverview.Application;
import se.sundsvall.partyoverview.integration.rabbitmq.SourceProperties;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.OK;

@ActiveProfiles("it")
@SpringBootTest(
	webEnvironment = WebEnvironment.RANDOM_PORT,
	classes = Application.class,
	properties = {
		"dept44.rabbitmq.enabled=false",
		// Port 1 makes any connection attempt to RabbitMQ fail the health check
		"spring.rabbitmq.port=1"
	})
@AutoConfigureTestRestTemplate
@ExtendWith(OutputCaptureExtension.class)
// The database is shared with the other integration tests, and an unclassified party role from them restricts the health
@Sql("/db/scripts/truncate.sql")
class ApplicationIT {

	@Autowired
	private ApplicationContext context;

	@Autowired
	private Environment environment;

	@Autowired
	private TestRestTemplate restTemplate;

	@Test
	void startsWithoutRabbitMq() {
		assertThat(context.getBeanNamesForType(org.springframework.amqp.rabbit.connection.ConnectionFactory.class)).isEmpty();

		final var health = restTemplate.getForEntity("/actuator/health", String.class);

		assertThat(health.getStatusCode()).isEqualTo(OK);
		assertThatJson(health.getBody()).inPath("status").isEqualTo("UP");
	}

	@Test
	void leavesTheRabbitHealthIndicatorToTheStarter() {
		assertThat(environment.containsProperty("management.health.rabbit.enabled")).isFalse();
	}

	@Test
	void createsTheSchedulerPoolWithTheConfiguredSize() {
		final var poolSize = environment.getProperty("spring.task.scheduling.pool.size", Integer.class);

		assertThat(poolSize).isEqualTo(4);
		assertThat(context.getBean("taskScheduler")).isInstanceOfSatisfying(ThreadPoolTaskScheduler.class,
			scheduler -> assertThat(scheduler.getScheduledThreadPoolExecutor().getCorePoolSize()).isEqualTo(poolSize));
	}

	@Test
	void bindsTheSources() {
		assertThat(context.getBean(SourceProperties.class).sources()).isNotEmpty();
	}

	@Test
	void masksPersonalDataInEveryCategory(final CapturedOutput output) {
		LoggerFactory.getLogger(ApplicationIT.class).info("pii-check {} {} {} {}",
			"f47ac10b-58cc-4372-a567-0e02b2c3d479", "199001011234", "john.doe@example.com", "070-123 45 67");

		assertThat(output).contains("pii-check")
			.doesNotContain("f47ac10b-58cc-4372-a567-0e02b2c3d479", "199001011234", "john.doe@example.com", "070-123 45 67");
	}
}
