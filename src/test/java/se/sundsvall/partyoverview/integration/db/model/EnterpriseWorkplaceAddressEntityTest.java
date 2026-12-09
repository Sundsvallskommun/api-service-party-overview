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

class EnterpriseWorkplaceAddressEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
		registerValueGenerator(() -> EnterpriseWorkplaceEntity.create().withId(randomUUID().toString()), EnterpriseWorkplaceEntity.class);
	}

	@Test
	void testBean() {
		assertThat(EnterpriseWorkplaceAddressEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToStringExcluding("workplace")));
	}

	@Test
	void testBuilderMethods() {
		final var id = "1f519220-977c-4497-8f87-c179fc2544ee";
		final var workplace = EnterpriseWorkplaceEntity.create().withId("eb5dbf40-22e5-4319-a3fc-259a445c9024");
		final var address = AddressEmbeddable.create().withAddressType(AddressType.POSTAL_ADDRESS).withStreet("Storgatan 1").withPostalCode("85230").withCity("Sundsvall");
		final var created = now().minusDays(4);

		final var entity = EnterpriseWorkplaceAddressEntity.create()
			.withId(id)
			.withWorkplace(workplace)
			.withAddress(address)
			.withCreated(created);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getId()).isEqualTo(id);
		assertThat(entity.getWorkplace()).isEqualTo(workplace);
		assertThat(entity.getAddress()).isEqualTo(address);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.toString()).contains("workplace='" + workplace.getId() + "'");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(EnterpriseWorkplaceAddressEntity.create()).hasAllNullFieldsOrProperties();
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = EnterpriseWorkplaceAddressEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
	}
}
