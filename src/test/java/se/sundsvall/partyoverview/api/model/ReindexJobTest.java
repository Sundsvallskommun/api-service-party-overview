package se.sundsvall.partyoverview.api.model;

import java.time.OffsetDateTime;
import java.util.Random;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static com.google.code.beanmatchers.BeanMatchers.registerValueGenerator;
import static java.time.ZoneId.systemDefault;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class ReindexJobTest {

	private static final Random RANDOM = new Random();

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> OffsetDateTime.now(systemDefault()).plusDays(RANDOM.nextInt(1000)), OffsetDateTime.class);
	}

	@Test
	void testBean() {
		assertThat(ReindexJob.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals()));
	}

	@Test
	void testBuilderMethods() {
		final var created = OffsetDateTime.now(systemDefault()).minusMinutes(5);
		final var finished = OffsetDateTime.now(systemDefault());

		final var job = ReindexJob.create()
			.withId("7d4c2b1a-3e5f-4a6b-8c7d-9e0f1a2b3c4d")
			.withStatus("COMPLETED")
			.withCreated(created)
			.withCreatedBy("joe01doe")
			.withFinished(finished);

		assertThat(job).hasNoNullFieldsOrProperties();
		assertThat(job.getId()).isEqualTo("7d4c2b1a-3e5f-4a6b-8c7d-9e0f1a2b3c4d");
		assertThat(job.getStatus()).isEqualTo("COMPLETED");
		assertThat(job.getCreated()).isEqualTo(created);
		assertThat(job.getCreatedBy()).isEqualTo("joe01doe");
		assertThat(job.getFinished()).isEqualTo(finished);
	}

	@Test
	void toStringLeavesTheCallerOut() {
		assertThat(ReindexJob.create().withId("id").withStatus("RUNNING").withCreatedBy("joe01doe").toString())
			.contains("id='id'", "status='RUNNING'")
			.doesNotContain("joe01doe");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(ReindexJob.create()).hasAllNullFieldsOrProperties();
		assertThat(new ReindexJob()).hasAllNullFieldsOrProperties();
	}
}
