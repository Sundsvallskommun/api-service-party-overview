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

class EnterpriseWorkplaceEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
		registerValueGenerator(() -> EnterpriseProfileEntity.create().withCustomerId(randomUUID().toString()), EnterpriseProfileEntity.class);
	}

	@Test
	void testBean() {
		assertThat(EnterpriseWorkplaceEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToStringExcluding("profile")));
	}

	@Test
	void testBuilderMethods() {
		final var id = "3c34c83f-6f26-40d8-a7c0-93e338de68aa";
		final var profile = EnterpriseProfileEntity.create().withCustomerId("c8256792-b52b-4677-9bcc-863618358802");
		final var cfarNumber = "cfarNumber";
		final var name = "name";
		final var ordinal = 5;
		final var mainWorkplace = true;
		final var employeeSizeCode = "employeeSizeCode";
		final var employeeSizeName = "employeeSizeName";
		final var phoneNumber = "phoneNumber";
		final var created = now().minusDays(10);

		final var entity = EnterpriseWorkplaceEntity.create()
			.withId(id)
			.withProfile(profile)
			.withCfarNumber(cfarNumber)
			.withName(name)
			.withOrdinal(ordinal)
			.withMainWorkplace(mainWorkplace)
			.withEmployeeSizeCode(employeeSizeCode)
			.withEmployeeSizeName(employeeSizeName)
			.withPhoneNumber(phoneNumber)
			.withCreated(created);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getId()).isEqualTo(id);
		assertThat(entity.getProfile()).isEqualTo(profile);
		assertThat(entity.getCfarNumber()).isEqualTo(cfarNumber);
		assertThat(entity.getName()).isEqualTo(name);
		assertThat(entity.getOrdinal()).isEqualTo(ordinal);
		assertThat(entity.isMainWorkplace()).isEqualTo(mainWorkplace);
		assertThat(entity.getEmployeeSizeCode()).isEqualTo(employeeSizeCode);
		assertThat(entity.getEmployeeSizeName()).isEqualTo(employeeSizeName);
		assertThat(entity.getPhoneNumber()).isEqualTo(phoneNumber);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.toString()).contains("profile='" + profile.getCustomerId() + "'");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(EnterpriseWorkplaceEntity.create()).hasAllNullFieldsOrPropertiesExcept("ordinal", "mainWorkplace");
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = EnterpriseWorkplaceEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
	}
}
