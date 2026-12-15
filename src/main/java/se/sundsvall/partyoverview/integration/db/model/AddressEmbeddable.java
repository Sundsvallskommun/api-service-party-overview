package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Enumerated;
import java.util.Objects;
import java.util.stream.Stream;

import static jakarta.persistence.EnumType.STRING;

/**
 * An address, with the same columns in {@code customer_address}, {@code contact} and
 * {@code enterprise_workplace_address}. The columns are nullable, and an address whose columns are all null is read as
 * null. The tables that require a type make {@code address_type} not null with {@code @AttributeOverride}.
 */
@Embeddable
public class AddressEmbeddable {

	@Enumerated(STRING)
	@Column(name = "address_type", columnDefinition = "varchar(32)")
	private AddressType addressType;

	@Column(name = "care_of", length = 255)
	private String careOf;

	@Column(name = "street", length = 255)
	private String street;

	@Column(name = "postal_code", length = 16)
	private String postalCode;

	@Column(name = "city", length = 255)
	private String city;

	@Column(name = "country", length = 255)
	private String country;

	public static AddressEmbeddable create() {
		return new AddressEmbeddable();
	}

	public AddressType getAddressType() {
		return addressType;
	}

	public void setAddressType(final AddressType addressType) {
		this.addressType = addressType;
	}

	public AddressEmbeddable withAddressType(final AddressType addressType) {
		this.addressType = addressType;
		return this;
	}

	public String getCareOf() {
		return careOf;
	}

	public void setCareOf(final String careOf) {
		this.careOf = careOf;
	}

	public AddressEmbeddable withCareOf(final String careOf) {
		this.careOf = careOf;
		return this;
	}

	public String getStreet() {
		return street;
	}

	public void setStreet(final String street) {
		this.street = street;
	}

	public AddressEmbeddable withStreet(final String street) {
		this.street = street;
		return this;
	}

	public String getPostalCode() {
		return postalCode;
	}

	public void setPostalCode(final String postalCode) {
		this.postalCode = postalCode;
	}

	public AddressEmbeddable withPostalCode(final String postalCode) {
		this.postalCode = postalCode;
		return this;
	}

	public String getCity() {
		return city;
	}

	public void setCity(final String city) {
		this.city = city;
	}

	public AddressEmbeddable withCity(final String city) {
		this.city = city;
		return this;
	}

	public String getCountry() {
		return country;
	}

	public void setCountry(final String country) {
		this.country = country;
	}

	public AddressEmbeddable withCountry(final String country) {
		this.country = country;
		return this;
	}

	/**
	 * @return true when a field other than the address type has a value
	 */
	public boolean hasAnyField() {
		return Stream.of(careOf, street, postalCode, city, country).anyMatch(Objects::nonNull);
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (o == null || getClass() != o.getClass()) {
			return false;
		}
		final var that = (AddressEmbeddable) o;
		return Objects.equals(addressType, that.addressType)
			&& Objects.equals(careOf, that.careOf)
			&& Objects.equals(street, that.street)
			&& Objects.equals(postalCode, that.postalCode)
			&& Objects.equals(city, that.city)
			&& Objects.equals(country, that.country);
	}

	@Override
	public int hashCode() {
		return Objects.hash(addressType, careOf, street, postalCode, city, country);
	}

	@Override
	public String toString() {
		return "AddressEmbeddable{"
			+ "addressType=" + addressType
			+ ", careOf='" + careOf + '\''
			+ ", street='" + street + '\''
			+ ", postalCode='" + postalCode + '\''
			+ ", city='" + city + '\''
			+ ", country='" + country + '\''
			+ '}';
	}
}
