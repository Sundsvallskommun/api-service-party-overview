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

class SniCodeTest {

	@Test
	void testBean() {
		assertThat(SniCode.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var code = "70100";
		final var name = "Verksamheter som utövas av huvudkontor";

		final var sniCode = SniCode.create()
			.withCode(code)
			.withName(name);

		assertThat(sniCode).hasNoNullFieldsOrProperties();
		assertThat(sniCode.getCode()).isEqualTo(code);
		assertThat(sniCode.getName()).isEqualTo(name);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(SniCode.create()).hasAllNullFieldsOrProperties();
		assertThat(new SniCode()).hasAllNullFieldsOrProperties();
	}
}
