package se.sundsvall.partyoverview.api.model;

import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class ParticipantTest {

	@Test
	void testBean() {
		assertThat(Participant.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals()));
	}

	@Test
	void testBuilderMethods() {
		final var type = "adAccount";
		final var value = "joe01doe";

		final var participant = Participant.create()
			.withType(type)
			.withValue(value);

		assertThat(participant).hasNoNullFieldsOrProperties();
		assertThat(participant.getType()).isEqualTo(type);
		assertThat(participant.getValue()).isEqualTo(value);
	}

	@Test
	void toStringLeavesTheValueOut() {
		assertThat(Participant.create().withType("adAccount").withValue("joe01doe").toString())
			.contains("adAccount")
			.doesNotContain("joe01doe");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(Participant.create()).hasAllNullFieldsOrProperties();
		assertThat(new Participant()).hasAllNullFieldsOrProperties();
	}
}
