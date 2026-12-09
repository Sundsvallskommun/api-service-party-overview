package se.sundsvall.partyoverview.integration.db.model;

import java.time.OffsetDateTime;
import java.util.Random;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanToString;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static com.google.code.beanmatchers.BeanMatchers.registerValueGenerator;
import static java.time.OffsetDateTime.now;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class AddressEmbeddableTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
	}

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
}
