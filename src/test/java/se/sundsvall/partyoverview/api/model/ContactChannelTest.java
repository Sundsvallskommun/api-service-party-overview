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

class ContactChannelTest {

	@Test
	void testBean() {
		assertThat(ContactChannel.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var type = "PHONE";
		final var value = "0701234567";

		final var contactChannel = ContactChannel.create()
			.withType(type)
			.withValue(value);

		assertThat(contactChannel).hasNoNullFieldsOrProperties();
		assertThat(contactChannel.getType()).isEqualTo(type);
		assertThat(contactChannel.getValue()).isEqualTo(value);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(ContactChannel.create()).hasAllNullFieldsOrProperties();
		assertThat(new ContactChannel()).hasAllNullFieldsOrProperties();
	}
}
