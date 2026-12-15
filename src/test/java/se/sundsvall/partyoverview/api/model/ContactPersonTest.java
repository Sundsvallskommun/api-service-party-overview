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

class ContactPersonTest {

	@Test
	void testBean() {
		assertThat(ContactPerson.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var namespace = "CONTACTCENTER";
		final var name = "Anna Andersson";
		final var role = "styrelseledamot";
		final var contactChannels = List.of(ContactChannel.create().withType("EMAIL").withValue("anna@example.com"));
		final var address = Address.create().withStreet("Storgatan 1");
		final var protectionLevel = "SECRECY_MARKING";
		final var classified = "J";
		final var protectedNr = "J";

		final var contactPerson = ContactPerson.create()
			.withNamespace(namespace)
			.withName(name)
			.withRole(role)
			.withContactChannels(contactChannels)
			.withAddress(address)
			.withProtectionLevel(protectionLevel)
			.withClassified(classified)
			.withProtectedNr(protectedNr);

		assertThat(contactPerson).hasNoNullFieldsOrProperties();
		assertThat(contactPerson.getNamespace()).isEqualTo(namespace);
		assertThat(contactPerson.getName()).isEqualTo(name);
		assertThat(contactPerson.getRole()).isEqualTo(role);
		assertThat(contactPerson.getContactChannels()).isEqualTo(contactChannels);
		assertThat(contactPerson.getAddress()).isEqualTo(address);
		assertThat(contactPerson.getProtectionLevel()).isEqualTo(protectionLevel);
		assertThat(contactPerson.getClassified()).isEqualTo(classified);
		assertThat(contactPerson.getProtectedNr()).isEqualTo(protectedNr);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(ContactPerson.create()).hasAllNullFieldsOrProperties();
		assertThat(new ContactPerson()).hasAllNullFieldsOrProperties();
	}
}
