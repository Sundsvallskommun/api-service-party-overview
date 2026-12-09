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

class CustomerLabelEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
		registerValueGenerator(() -> CustomerEntity.create().withId(randomUUID().toString()), CustomerEntity.class);
		registerValueGenerator(() -> LabelEntity.create().withId(randomUUID().toString()), LabelEntity.class);
	}

	@Test
	void testBean() {
		assertThat(CustomerLabelEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToStringExcluding("customer", "label")));
	}

	@Test
	void testBuilderMethods() {
		final var id = CustomerLabelId.create().withCustomerId("e5c5a6ba-0fa0-447a-9fe7-76fae4c843ae").withLabelId("7d4bac68-2b47-4a62-b593-4aabad423f50");
		final var customer = CustomerEntity.create().withId("b0b8ce17-593e-416f-9e5f-508ba3816063");
		final var label = LabelEntity.create().withId("a75bf4b8-0396-4a4e-92d9-ee098c9d4a4d");
		final var created = now().minusDays(4);
		final var createdBy = "createdBy";

		final var entity = CustomerLabelEntity.create()
			.withId(id)
			.withCustomer(customer)
			.withLabel(label)
			.withCreated(created)
			.withCreatedBy(createdBy);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getId()).isEqualTo(id);
		assertThat(entity.getCustomer()).isEqualTo(customer);
		assertThat(entity.getLabel()).isEqualTo(label);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.getCreatedBy()).isEqualTo(createdBy);
		assertThat(entity.toString()).contains("customer='" + customer.getId() + "'");
		assertThat(entity.toString()).contains("label='" + label.getId() + "'");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(CustomerLabelEntity.create()).hasAllNullFieldsOrPropertiesExcept("id");
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = CustomerLabelEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
	}
}
