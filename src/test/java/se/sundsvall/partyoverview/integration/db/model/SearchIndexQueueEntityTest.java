package se.sundsvall.partyoverview.integration.db.model;

import java.time.OffsetDateTime;
import java.util.Random;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEqualsExcluding;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCodeExcluding;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanToStringExcluding;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSettersExcluding;
import static com.google.code.beanmatchers.BeanMatchers.registerValueGenerator;
import static java.time.OffsetDateTime.now;
import static java.time.temporal.ChronoUnit.MILLIS;
import static java.time.temporal.ChronoUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class SearchIndexQueueEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
	}

	@Test
	void testBean() {
		assertThat(SearchIndexQueueEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSettersExcluding("id", "new"),
			hasValidBeanHashCodeExcluding("id", "new"),
			hasValidBeanEqualsExcluding("id", "new"),
			hasValidBeanToStringExcluding("id", "new")));
	}

	@Test
	void testBuilderMethods() {
		final var customerId = "1148c2cf-b87b-43c9-9a69-e566854819ac";
		final var version = 2L;
		final var attempts = 4;
		final var prioritized = true;
		final var created = now().minusDays(5);

		final var entity = SearchIndexQueueEntity.create()
			.withCustomerId(customerId)
			.withVersion(version)
			.withAttempts(attempts)
			.withPrioritized(prioritized)
			.withCreated(created);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getCustomerId()).isEqualTo(customerId);
		assertThat(entity.getVersion()).isEqualTo(version);
		assertThat(entity.getAttempts()).isEqualTo(attempts);
		assertThat(entity.isPrioritized()).isEqualTo(prioritized);
		assertThat(entity.getCreated()).isEqualTo(created);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(SearchIndexQueueEntity.create()).hasAllNullFieldsOrPropertiesExcept("version", "attempts", "prioritized", "stored");
	}

	@Test
	void idIsCustomerId() {
		final var entity = SearchIndexQueueEntity.create().withCustomerId("1148c2cf-b87b-43c9-9a69-e566854819ac");

		assertThat(entity.getId()).isEqualTo(entity.getCustomerId());
		assertThat(entity.isNew()).isTrue();
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = SearchIndexQueueEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
	}
}
