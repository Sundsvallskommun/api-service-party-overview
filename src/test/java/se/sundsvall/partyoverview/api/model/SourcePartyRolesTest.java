package se.sundsvall.partyoverview.api.model;

import java.util.List;
import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanToString;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class SourcePartyRolesTest {

	@Test
	void testBean() {
		assertThat(SourcePartyRoles.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var source = "CASE_DATA";
		final var roles = List.of(PartyRole.create().withRole("APPLICANT"));

		final var sourcePartyRoles = SourcePartyRoles.create()
			.withSource(source)
			.withRoles(roles);

		assertThat(sourcePartyRoles).hasNoNullFieldsOrProperties();
		assertThat(sourcePartyRoles.getSource()).isEqualTo(source);
		assertThat(sourcePartyRoles.getRoles()).isEqualTo(roles);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(SourcePartyRoles.create()).hasAllNullFieldsOrProperties();
		assertThat(new SourcePartyRoles()).hasAllNullFieldsOrProperties();
	}
}
