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

class EngagementRoleIdTest {

	@Test
	void testBean() {
		assertThat(EngagementRoleId.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var engagementId = "engagementId";
		final var role = "role";

		final var entity = EngagementRoleId.create()
			.withEngagementId(engagementId)
			.withRole(role);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getEngagementId()).isEqualTo(engagementId);
		assertThat(entity.getRole()).isEqualTo(role);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(EngagementRoleId.create()).hasAllNullFieldsOrProperties();
	}
}
