package se.sundsvall.partyoverview.integration.db.model;

import java.time.OffsetDateTime;
import java.util.Random;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanToStringExcluding;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static com.google.code.beanmatchers.BeanMatchers.registerValueGenerator;
import static java.time.OffsetDateTime.now;
import static java.time.temporal.ChronoUnit.MILLIS;
import static java.time.temporal.ChronoUnit.SECONDS;
import static java.util.UUID.randomUUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class EngagementHistoryEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
		registerValueGenerator(() -> EngagementEntity.create().withId(randomUUID().toString()), EngagementEntity.class);
	}

	@Test
	void testBean() {
		assertThat(EngagementHistoryEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToStringExcluding("engagement")));
	}

	@Test
	void testBuilderMethods() {
		final var id = "9ff862b3-d3c8-41fb-a634-f7dccc70202a";
		final var type = "UPDATED";
		final var description = "description";
		final var performedByType = "AD_ACCOUNT";
		final var performedBy = "joe01doe";
		final var occurred = now().minusDays(2);
		final var created = now().minusDays(1);
		final var engagement = EngagementEntity.create().withId("7887042c-0efd-42c2-a463-030fb6553cac");

		final var entity = EngagementHistoryEntity.create()
			.withId(id)
			.withType(type)
			.withDescription(description)
			.withPerformedByType(performedByType)
			.withPerformedBy(performedBy)
			.withOccurred(occurred)
			.withCreated(created)
			.withEngagement(engagement);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getId()).isEqualTo(id);
		assertThat(entity.getType()).isEqualTo(type);
		assertThat(entity.getDescription()).isEqualTo(description);
		assertThat(entity.getPerformedByType()).isEqualTo(performedByType);
		assertThat(entity.getPerformedBy()).isEqualTo(performedBy);
		assertThat(entity.getOccurred()).isEqualTo(occurred);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.getEngagement()).isEqualTo(engagement);
		assertThat(entity.toString()).contains("engagement='" + engagement.getId() + "'");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(EngagementHistoryEntity.create()).hasAllNullFieldsOrProperties();
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = EngagementHistoryEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
	}
}
