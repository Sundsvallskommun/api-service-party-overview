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

class EnterpriseWorkplaceSniCodeEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
		registerValueGenerator(() -> EnterpriseWorkplaceEntity.create().withId(randomUUID().toString()), EnterpriseWorkplaceEntity.class);
	}

	@Test
	void testBean() {
		assertThat(EnterpriseWorkplaceSniCodeEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToStringExcluding("workplace")));
	}

	@Test
	void testBuilderMethods() {
		final var id = "ca2c8e82-af62-40bb-8d29-c9267950345a";
		final var workplace = EnterpriseWorkplaceEntity.create().withId("5b44f602-6480-4110-b20f-fdfe1c7c0a18");
		final var ordinal = 3;
		final var sniCode = "sniCode";
		final var name = "name";
		final var created = now().minusDays(6);

		final var entity = EnterpriseWorkplaceSniCodeEntity.create()
			.withId(id)
			.withWorkplace(workplace)
			.withOrdinal(ordinal)
			.withSniCode(sniCode)
			.withName(name)
			.withCreated(created);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getId()).isEqualTo(id);
		assertThat(entity.getWorkplace()).isEqualTo(workplace);
		assertThat(entity.getOrdinal()).isEqualTo(ordinal);
		assertThat(entity.getSniCode()).isEqualTo(sniCode);
		assertThat(entity.getName()).isEqualTo(name);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.toString()).contains("workplace='" + workplace.getId() + "'");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(EnterpriseWorkplaceSniCodeEntity.create()).hasAllNullFieldsOrPropertiesExcept("ordinal");
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = EnterpriseWorkplaceSniCodeEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
	}
}
