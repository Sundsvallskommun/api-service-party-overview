package se.sundsvall.partyoverview.integration.db.model;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanToString;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POSTAL_ADDRESS;

class AddressEmbeddableTest {

	@Test
	void testBean() {
		assertThat(AddressEmbeddable.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var addressType = AddressType.VISITING_ADDRESS;
		final var careOf = "careOf";
		final var street = "street";
		final var postalCode = "postalCode";
		final var city = "city";
		final var country = "country";

		final var entity = AddressEmbeddable.create()
			.withAddressType(addressType)
			.withCareOf(careOf)
			.withStreet(street)
			.withPostalCode(postalCode)
			.withCity(city)
			.withCountry(country);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getAddressType()).isEqualTo(addressType);
		assertThat(entity.getCareOf()).isEqualTo(careOf);
		assertThat(entity.getStreet()).isEqualTo(street);
		assertThat(entity.getPostalCode()).isEqualTo(postalCode);
		assertThat(entity.getCity()).isEqualTo(city);
		assertThat(entity.getCountry()).isEqualTo(country);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(AddressEmbeddable.create()).hasAllNullFieldsOrProperties();
	}

	@ParameterizedTest
	@MethodSource("addressesWithOneField")
	void hasAnyFieldWithOneField(final AddressEmbeddable address) {
		assertThat(address.hasAnyField()).isTrue();
	}

	@Test
	void hasNoFieldWithOnlyTheType() {
		assertThat(AddressEmbeddable.create().withAddressType(POSTAL_ADDRESS).hasAnyField()).isFalse();
	}

	private static Stream<AddressEmbeddable> addressesWithOneField() {
		return Stream.of(
			AddressEmbeddable.create().withCareOf("c/o Andersson"),
			AddressEmbeddable.create().withStreet("Storgatan 1"),
			AddressEmbeddable.create().withPostalCode("85230"),
			AddressEmbeddable.create().withCity("Sundsvall"),
			AddressEmbeddable.create().withCountry("Sverige"));
	}
}
