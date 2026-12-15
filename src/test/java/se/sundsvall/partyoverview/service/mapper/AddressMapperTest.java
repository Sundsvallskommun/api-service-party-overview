package se.sundsvall.partyoverview.service.mapper;

import java.util.List;
import org.junit.jupiter.api.Test;
import se.sundsvall.partyoverview.api.model.Address;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.INVOICE_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POPULATION_REGISTRATION_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POSTAL_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.SEPARATE_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.VISITING_ADDRESS;

class AddressMapperTest {

	@Test
	void toAddressesSortsByTypeAndKeepsTheOrderWithinAType() {
		final var addresses = List.of(
			AddressEmbeddable.create().withAddressType(SEPARATE_ADDRESS).withStreet("A-gatan 1"),
			AddressEmbeddable.create().withAddressType(POSTAL_ADDRESS).withStreet("C-gatan 1"),
			AddressEmbeddable.create().withAddressType(POPULATION_REGISTRATION_ADDRESS).withStreet("D-gatan 1"),
			AddressEmbeddable.create().withAddressType(INVOICE_ADDRESS).withStreet("E-gatan 1"),
			AddressEmbeddable.create().withAddressType(POSTAL_ADDRESS).withStreet("A-gatan 2"),
			AddressEmbeddable.create().withAddressType(VISITING_ADDRESS).withStreet("F-gatan 1"));

		assertThat(AddressMapper.toAddresses(addresses)).extracting(Address::getType, Address::getStreet).containsExactly(
			tuple("POSTAL_ADDRESS", "C-gatan 1"),
			tuple("POSTAL_ADDRESS", "A-gatan 2"),
			tuple("VISITING_ADDRESS", "F-gatan 1"),
			tuple("INVOICE_ADDRESS", "E-gatan 1"),
			tuple("POPULATION_REGISTRATION_ADDRESS", "D-gatan 1"),
			tuple("SEPARATE_ADDRESS", "A-gatan 1"));
	}

	@Test
	void toAddress() {
		final var address = AddressEmbeddable.create()
			.withAddressType(VISITING_ADDRESS)
			.withCareOf("Anna Andersson")
			.withStreet("Storgatan 1")
			.withPostalCode("85230")
			.withCity("Sundsvall")
			.withCountry("Sverige");

		assertThat(AddressMapper.toAddress(address)).isEqualTo(Address.create()
			.withType("VISITING_ADDRESS")
			.withCareOf("Anna Andersson")
			.withStreet("Storgatan 1")
			.withPostalCode("85230")
			.withCity("Sundsvall")
			.withCountry("Sverige"));
	}

	@Test
	void toAddressOfNull() {
		assertThat(AddressMapper.toAddress(null)).isNull();
		assertThat(AddressMapper.toAddresses(List.of())).isEmpty();
	}
}
