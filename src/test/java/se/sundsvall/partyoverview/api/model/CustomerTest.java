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

class CustomerTest {

	@Test
	void testBean() {
		assertThat(Customer.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var partyId = "81471222-5798-11e9-ae24-57fa13b361e1";
		final var partyType = "ENTERPRISE";
		final var protectionLevel = "UNKNOWN";
		final var classified = "J";
		final var protectedNr = "J";
		final var name = "Svenska Cellulosa AB";
		final var addresses = List.of(Address.create().withStreet("Storgatan 1"));
		final var contactChannels = List.of(ContactChannel.create().withType("PHONE"));
		final var contactPersons = List.of(ContactPerson.create().withName("Anna Andersson"));
		final var enterpriseProfile = EnterpriseProfile.create().withCompanyForm("Aktiebolag");

		final var customer = Customer.create()
			.withPartyId(partyId)
			.withPartyType(partyType)
			.withProtectionLevel(protectionLevel)
			.withClassified(classified)
			.withProtectedNr(protectedNr)
			.withName(name)
			.withAddresses(addresses)
			.withContactChannels(contactChannels)
			.withContactPersons(contactPersons)
			.withEnterpriseProfile(enterpriseProfile);

		assertThat(customer).hasNoNullFieldsOrProperties();
		assertThat(customer.getPartyId()).isEqualTo(partyId);
		assertThat(customer.getPartyType()).isEqualTo(partyType);
		assertThat(customer.getProtectionLevel()).isEqualTo(protectionLevel);
		assertThat(customer.getClassified()).isEqualTo(classified);
		assertThat(customer.getProtectedNr()).isEqualTo(protectedNr);
		assertThat(customer.getName()).isEqualTo(name);
		assertThat(customer.getAddresses()).isEqualTo(addresses);
		assertThat(customer.getContactChannels()).isEqualTo(contactChannels);
		assertThat(customer.getContactPersons()).isEqualTo(contactPersons);
		assertThat(customer.getEnterpriseProfile()).isEqualTo(enterpriseProfile);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(Customer.create()).hasAllNullFieldsOrProperties();
		assertThat(new Customer()).hasAllNullFieldsOrProperties();
	}
}
