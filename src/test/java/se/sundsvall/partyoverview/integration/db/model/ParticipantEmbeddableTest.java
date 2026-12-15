package se.sundsvall.partyoverview.integration.db.model;

import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanToString;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class ParticipantEmbeddableTest {

	@Test
	void testBean() {
		assertThat(ParticipantEmbeddable.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var type = ParticipantType.AD_ACCOUNT;
		final var value = "Anna@example.com";

		final var entity = ParticipantEmbeddable.create()
			.withType(type)
			.withValue(value);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getType()).isEqualTo(type);
		assertThat(entity.getValue()).isEqualTo(value);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(ParticipantEmbeddable.create()).hasAllNullFieldsOrProperties();
	}
}
