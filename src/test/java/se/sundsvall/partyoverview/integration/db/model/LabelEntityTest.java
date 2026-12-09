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

class LabelEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
	}

	@Test
	void testBean() {
		assertThat(LabelEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSettersExcluding("namespaceKey", "nameKey"),
			hasValidBeanHashCodeExcluding("namespaceKey", "nameKey"),
			hasValidBeanEqualsExcluding("namespaceKey", "nameKey"),
			hasValidBeanToStringExcluding("namespaceKey", "nameKey")));
	}

	@Test
	void testBuilderMethods() {
		final var id = "7292da5f-5613-4e2d-80bf-4e23483fea6e";
		final var municipalityId = "municipalityId";
		final var namespace = "namespace";
		final var name = "name";
		final var created = now().minusDays(7);
		final var createdBy = "createdBy";

		final var entity = LabelEntity.create()
			.withId(id)
			.withMunicipalityId(municipalityId)
			.withNamespace(namespace)
			.withName(name)
			.withCreated(created)
			.withCreatedBy(createdBy);

		assertThat(entity).hasNoNullFieldsOrPropertiesExcept("namespaceKey", "nameKey");
		assertThat(entity.getId()).isEqualTo(id);
		assertThat(entity.getMunicipalityId()).isEqualTo(municipalityId);
		assertThat(entity.getNamespace()).isEqualTo(namespace);
		assertThat(entity.getName()).isEqualTo(name);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.getCreatedBy()).isEqualTo(createdBy);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(LabelEntity.create()).hasAllNullFieldsOrProperties();
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = LabelEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
	}
}
