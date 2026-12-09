package se.sundsvall.partyoverview.integration.db.model;

import java.time.LocalDate;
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

class EnterpriseProceedingEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
		registerValueGenerator(() -> LocalDate.now().plusDays(new Random().nextInt(1000)), LocalDate.class);
		registerValueGenerator(() -> EnterpriseProfileEntity.create().withCustomerId(randomUUID().toString()), EnterpriseProfileEntity.class);
	}

	@Test
	void testBean() {
		assertThat(EnterpriseProceedingEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToStringExcluding("profile")));
	}

	@Test
	void testBuilderMethods() {
		final var id = "26f25227-13a6-499e-aebd-26ecf79bf3a6";
		final var profile = EnterpriseProfileEntity.create().withCustomerId("1396b37c-5c04-4c09-a32e-1b5f2a5ae77e");
		final var code = "code";
		final var name = "name";
		final var started = LocalDate.of(2020, 1, 5);
		final var created = now().minusDays(6);

		final var entity = EnterpriseProceedingEntity.create()
			.withId(id)
			.withProfile(profile)
			.withCode(code)
			.withName(name)
			.withStarted(started)
			.withCreated(created);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getId()).isEqualTo(id);
		assertThat(entity.getProfile()).isEqualTo(profile);
		assertThat(entity.getCode()).isEqualTo(code);
		assertThat(entity.getName()).isEqualTo(name);
		assertThat(entity.getStarted()).isEqualTo(started);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.toString()).contains("profile='" + profile.getCustomerId() + "'");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(EnterpriseProceedingEntity.create()).hasAllNullFieldsOrProperties();
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = EnterpriseProceedingEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
	}
}
