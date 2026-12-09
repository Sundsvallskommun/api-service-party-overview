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

class CustomerAddressEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
		registerValueGenerator(() -> CustomerEntity.create().withId(randomUUID().toString()), CustomerEntity.class);
	}

	@Test
	void testBean() {
		assertThat(CustomerAddressEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToStringExcluding("customer")));
	}

	@Test
	void testBuilderMethods() {
		final var id = "0884dcf8-6dd6-431f-babf-78e375bc7d40";
		final var customer = CustomerEntity.create().withId("146dd52e-a871-47f4-b3d0-368b59bea22e");
		final var address = AddressEmbeddable.create().withAddressType(AddressType.POSTAL_ADDRESS).withStreet("Storgatan 1").withPostalCode("85230").withCity("Sundsvall");
		final var created = now().minusDays(4);

		final var entity = CustomerAddressEntity.create()
			.withId(id)
			.withCustomer(customer)
			.withAddress(address)
			.withCreated(created);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getId()).isEqualTo(id);
		assertThat(entity.getCustomer()).isEqualTo(customer);
		assertThat(entity.getAddress()).isEqualTo(address);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.toString()).contains("customer='" + customer.getId() + "'");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(CustomerAddressEntity.create()).hasAllNullFieldsOrProperties();
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = CustomerAddressEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
	}
}
