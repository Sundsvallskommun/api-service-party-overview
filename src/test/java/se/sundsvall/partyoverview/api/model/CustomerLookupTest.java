package se.sundsvall.partyoverview.api.model;

import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class CustomerLookupTest {

	@Test
	void testBean() {
		assertThat(CustomerLookup.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals()));
	}

	@Test
	void testBuilderMethods() {
		final var legalId = "5563793586";
		final var partyType = "ENTERPRISE";

		final var customerLookup = CustomerLookup.create()
			.withLegalId(legalId)
			.withPartyType(partyType);

		assertThat(customerLookup).hasNoNullFieldsOrProperties();
		assertThat(customerLookup.getLegalId()).isEqualTo(legalId);
		assertThat(customerLookup.getPartyType()).isEqualTo(partyType);
	}

	@Test
	void toStringLeavesTheNumberOut() {
		final var lookup = CustomerLookup.create()
			.withLegalId("5563793586")
			.withPartyType("ENTERPRISE");

		assertThat(lookup.toString())
			.contains("ENTERPRISE")
			.doesNotContain("5563793586");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(CustomerLookup.create()).hasAllNullFieldsOrProperties();
		assertThat(new CustomerLookup()).hasAllNullFieldsOrProperties();
	}
}
