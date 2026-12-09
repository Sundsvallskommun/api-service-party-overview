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

class EngagementRoleEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
		registerValueGenerator(() -> EngagementEntity.create().withId(randomUUID().toString()), EngagementEntity.class);
	}

	@Test
	void testBean() {
		assertThat(EngagementRoleEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToStringExcluding("engagement")));
	}

	@Test
	void testBuilderMethods() {
		final var id = EngagementRoleId.create().withEngagementId("4e69ac48-fcc7-4617-b556-fd8001256dd5").withRole("APPLICANT");
		final var engagement = EngagementEntity.create().withId("6425853b-df28-4661-bf59-37fab77da582");
		final var created = now().minusDays(3);

		final var entity = EngagementRoleEntity.create()
			.withId(id)
			.withEngagement(engagement)
			.withCreated(created);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getId()).isEqualTo(id);
		assertThat(entity.getEngagement()).isEqualTo(engagement);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.toString()).contains("engagement='" + engagement.getId() + "'");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(EngagementRoleEntity.create()).hasAllNullFieldsOrPropertiesExcept("id");
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = EngagementRoleEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
	}
}
