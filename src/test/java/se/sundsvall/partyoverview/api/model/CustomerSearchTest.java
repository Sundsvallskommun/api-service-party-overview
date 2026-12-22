package se.sundsvall.partyoverview.api.model;

import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class CustomerSearchTest {

	@Test
	void testBean() {
		assertThat(CustomerSearch.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals()));
	}

	@Test
	void testBuilderMethods() {
		final var query = "Anna Sundsvall";
		final var partyType = "PRIVATE";

		final var search = CustomerSearch.create()
			.withQuery(query)
			.withPartyType(partyType);

		assertThat(search).hasNoNullFieldsOrProperties();
		assertThat(search.getQuery()).isEqualTo(query);
		assertThat(search.getPartyType()).isEqualTo(partyType);
	}

	@Test
	void toStringLeavesTheQueryOut() {
		final var search = CustomerSearch.create()
			.withQuery("Anna Sundsvall")
			.withPartyType("PRIVATE");

		assertThat(search.toString())
			.contains("PRIVATE")
			.doesNotContain("Anna", "Sundsvall");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(CustomerSearch.create()).hasAllNullFieldsOrProperties();
		assertThat(new CustomerSearch()).hasAllNullFieldsOrProperties();
	}
}
