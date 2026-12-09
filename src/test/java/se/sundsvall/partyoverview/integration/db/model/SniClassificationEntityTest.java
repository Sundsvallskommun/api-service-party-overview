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
import static java.util.UUID.randomUUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class SniClassificationEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
		registerValueGenerator(() -> SniClassificationEntity.create().withCode(randomUUID().toString()), SniClassificationEntity.class);
	}

	@Test
	void testBean() {
		assertThat(SniClassificationEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSettersExcluding("id", "new"),
			hasValidBeanHashCodeExcluding("id", "new"),
			hasValidBeanEqualsExcluding("id", "new"),
			hasValidBeanToStringExcluding("parent", "id", "new")));
	}

	@Test
	void idIsCode() {
		final var entity = SniClassificationEntity.create().withCode("56300");

		assertThat(entity.getId()).isEqualTo("56300");
		assertThat(entity.isNew()).isTrue();
	}

	@Test
	void testBuilderMethods() {
		final var code = "56300";
		final var level = SniLevel.SUBCLASS;
		final var parent = SniClassificationEntity.create().withCode("5630");
		final var name = "name";
		final var created = now().minusDays(5);
		final var modified = now().minusDays(6);

		final var entity = SniClassificationEntity.create()
			.withCode(code)
			.withLevel(level)
			.withParent(parent)
			.withName(name)
			.withCreated(created)
			.withModified(modified);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getCode()).isEqualTo(code);
		assertThat(entity.getLevel()).isEqualTo(level);
		assertThat(entity.getParent()).isEqualTo(parent);
		assertThat(entity.getName()).isEqualTo(name);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.getModified()).isEqualTo(modified);
		assertThat(entity.toString()).contains("parent='" + parent.getCode() + "'");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(SniClassificationEntity.create()).hasAllNullFieldsOrPropertiesExcept("stored");
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = SniClassificationEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
		assertThat(entity.getModified()).isNull();
	}

	@Test
	void onUpdateSetsModifiedTruncatedToMillisAndKeepsCreated() {
		final var created = now().minusDays(1).truncatedTo(MILLIS);
		final var entity = SniClassificationEntity.create().withCreated(created);

		entity.onUpdate();

		assertThat(entity.getModified()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getModified().truncatedTo(MILLIS));
		assertThat(entity.getCreated()).isEqualTo(created);
	}
}
