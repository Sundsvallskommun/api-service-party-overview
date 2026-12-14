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

class AddressTest {

	@Test
	void testBean() {
		assertThat(Address.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var type = "POSTAL_ADDRESS";
		final var careOf = "Anna Andersson";
		final var street = "Storgatan 1";
		final var postalCode = "85230";
		final var city = "Sundsvall";
		final var country = "Sverige";

		final var address = Address.create()
			.withType(type)
			.withCareOf(careOf)
			.withStreet(street)
			.withPostalCode(postalCode)
			.withCity(city)
			.withCountry(country);

		assertThat(address).hasNoNullFieldsOrProperties();
		assertThat(address.getType()).isEqualTo(type);
		assertThat(address.getCareOf()).isEqualTo(careOf);
		assertThat(address.getStreet()).isEqualTo(street);
		assertThat(address.getPostalCode()).isEqualTo(postalCode);
		assertThat(address.getCity()).isEqualTo(city);
		assertThat(address.getCountry()).isEqualTo(country);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(Address.create()).hasAllNullFieldsOrProperties();
		assertThat(new Address()).hasAllNullFieldsOrProperties();
	}
}
