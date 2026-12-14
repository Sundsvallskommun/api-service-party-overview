package se.sundsvall.partyoverview.service.mapper;

import java.util.Collection;
import java.util.List;
import se.sundsvall.partyoverview.api.model.Address;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;

import static java.util.Comparator.comparing;

public final class AddressMapper {

	private AddressMapper() {}

	/**
	 * Sorts the addresses by type, in the order POSTAL_ADDRESS, VISITING_ADDRESS, INVOICE_ADDRESS,
	 * POPULATION_REGISTRATION_ADDRESS and SEPARATE_ADDRESS, and keeps their order within a type.
	 *
	 * @param  addresses the addresses, in the order they have within a type, such as by street
	 * @return           the addresses
	 */
	public static List<Address> toAddresses(final Collection<AddressEmbeddable> addresses) {
		return addresses.stream()
			.sorted(comparing(AddressEmbeddable::getAddressType))
			.map(AddressMapper::toAddress)
			.toList();
	}

	/**
	 * @param  address an address, or null
	 * @return         the address, or null
	 */
	public static Address toAddress(final AddressEmbeddable address) {
		if (address == null) {
			return null;
		}
		return Address.create()
			.withType(address.getAddressType() == null ? null : address.getAddressType().name())
			.withCareOf(address.getCareOf())
			.withStreet(address.getStreet())
			.withPostalCode(address.getPostalCode())
			.withCity(address.getCity())
			.withCountry(address.getCountry());
	}
}
