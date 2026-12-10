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

class PartyRoleTest {

	@Test
	void testBean() {
		assertThat(PartyRole.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var namespace = "CONTACTCENTER";
		final var role = "APPLICANT";
		final var classification = "CUSTOMER";

		final var partyRole = PartyRole.create()
			.withNamespace(namespace)
			.withRole(role)
			.withClassification(classification);

		assertThat(partyRole).hasNoNullFieldsOrProperties();
		assertThat(partyRole.getNamespace()).isEqualTo(namespace);
		assertThat(partyRole.getRole()).isEqualTo(role);
		assertThat(partyRole.getClassification()).isEqualTo(classification);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(PartyRole.create()).hasAllNullFieldsOrProperties();
		assertThat(new PartyRole()).hasAllNullFieldsOrProperties();
	}
}
