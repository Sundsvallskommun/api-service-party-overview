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

class NamedCodeTest {

	@Test
	void testBean() {
		assertThat(NamedCode.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var code = "49";
		final var name = "Övriga aktiebolag";

		final var namedCode = NamedCode.create()
			.withCode(code)
			.withName(name);

		assertThat(namedCode).hasNoNullFieldsOrProperties();
		assertThat(namedCode.getCode()).isEqualTo(code);
		assertThat(namedCode.getName()).isEqualTo(name);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(NamedCode.create()).hasAllNullFieldsOrProperties();
		assertThat(new NamedCode()).hasAllNullFieldsOrProperties();
	}
}
