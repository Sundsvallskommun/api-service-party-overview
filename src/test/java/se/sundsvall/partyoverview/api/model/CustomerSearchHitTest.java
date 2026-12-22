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

class CustomerSearchHitTest {

	@Test
	void testBean() {
		assertThat(CustomerSearchHit.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var partyId = "81471222-5798-11e9-ae24-57fa13b361e1";
		final var partyType = "PRIVATE";
		final var protectionLevel = "SECRECY_MARKING";
		final var classified = "J";
		final var protectedNr = "N";
		final var name = "Anna Andersson";
		final var addresses = List.of(Address.create().withStreet("Storgatan 1"));

		final var hit = CustomerSearchHit.create()
			.withPartyId(partyId)
			.withPartyType(partyType)
			.withProtectionLevel(protectionLevel)
			.withClassified(classified)
			.withProtectedNr(protectedNr)
			.withName(name)
			.withAddresses(addresses)
			.withHasProtectedContacts(true);

		assertThat(hit).hasNoNullFieldsOrProperties();
		assertThat(hit.getPartyId()).isEqualTo(partyId);
		assertThat(hit.getPartyType()).isEqualTo(partyType);
		assertThat(hit.getProtectionLevel()).isEqualTo(protectionLevel);
		assertThat(hit.getClassified()).isEqualTo(classified);
		assertThat(hit.getProtectedNr()).isEqualTo(protectedNr);
		assertThat(hit.getName()).isEqualTo(name);
		assertThat(hit.getAddresses()).isEqualTo(addresses);
		assertThat(hit.isHasProtectedContacts()).isTrue();
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(CustomerSearchHit.create()).hasAllNullFieldsOrPropertiesExcept("hasProtectedContacts");
		assertThat(new CustomerSearchHit()).hasAllNullFieldsOrPropertiesExcept("hasProtectedContacts");
	}
}
