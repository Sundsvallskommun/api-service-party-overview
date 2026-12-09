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

class PartyRoleEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
	}

	@Test
	void testBean() {
		assertThat(PartyRoleEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSettersExcluding("namespaceKey", "roleKey"),
			hasValidBeanHashCodeExcluding("namespaceKey", "roleKey"),
			hasValidBeanEqualsExcluding("namespaceKey", "roleKey"),
			hasValidBeanToStringExcluding("namespaceKey", "roleKey")));
	}

	@Test
	void testBuilderMethods() {
		final var id = "8ead09d7-b169-4520-ad3a-6cc2bc68f95d";
		final var municipalityId = "municipalityId";
		final var source = "source";
		final var namespace = "namespace";
		final var role = "role";
		final var classification = RoleClassification.CONTACT_PERSON;
		final var created = now().minusDays(9);
		final var createdBy = "createdBy";

		final var entity = PartyRoleEntity.create()
			.withId(id)
			.withMunicipalityId(municipalityId)
			.withSource(source)
			.withNamespace(namespace)
			.withRole(role)
			.withClassification(classification)
			.withCreated(created)
			.withCreatedBy(createdBy);

		assertThat(entity).hasNoNullFieldsOrPropertiesExcept("namespaceKey", "roleKey");
		assertThat(entity.getId()).isEqualTo(id);
		assertThat(entity.getMunicipalityId()).isEqualTo(municipalityId);
		assertThat(entity.getSource()).isEqualTo(source);
		assertThat(entity.getNamespace()).isEqualTo(namespace);
		assertThat(entity.getRole()).isEqualTo(role);
		assertThat(entity.getClassification()).isEqualTo(classification);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.getCreatedBy()).isEqualTo(createdBy);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(PartyRoleEntity.create()).hasAllNullFieldsOrProperties();
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = PartyRoleEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
	}
}
