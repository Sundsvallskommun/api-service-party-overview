package se.sundsvall.partyoverview.api.model;

import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanToString;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class PerformedByTest {

	@Test
	void testBean() {
		assertThat(PerformedBy.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var type = "adAccount";
		final var value = "joe01doe";

		final var performedBy = PerformedBy.create()
			.withType(type)
			.withValue(value);

		assertThat(performedBy).hasNoNullFieldsOrProperties();
		assertThat(performedBy.getType()).isEqualTo(type);
		assertThat(performedBy.getValue()).isEqualTo(value);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(PerformedBy.create()).hasAllNullFieldsOrProperties();
		assertThat(new PerformedBy()).hasAllNullFieldsOrProperties();
	}
}
