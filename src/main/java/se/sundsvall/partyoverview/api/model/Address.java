package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Objects;

@Schema(description = "An address")
public class Address {

	@Schema(description = "The type of address", examples = "POSTAL_ADDRESS", allowableValues = {
		"POSTAL_ADDRESS", "VISITING_ADDRESS", "INVOICE_ADDRESS", "POPULATION_REGISTRATION_ADDRESS", "SEPARATE_ADDRESS"
	})
	private String type;

	@Schema(description = "Care of", examples = "Anna Andersson")
	private String careOf;

	@Schema(description = "Street address", examples = "Storgatan 1")
	private String street;

	@Schema(description = "Postal code", examples = "85230")
	private String postalCode;

	@Schema(description = "City", examples = "SUNDSVALL")
	private String city;

	@Schema(description = "Country", examples = "Sverige")
	private String country;

	public static Address create() {
		return new Address();
	}

	public String getType() {
		return type;
	}

	public void setType(final String type) {
		this.type = type;
	}

	public Address withType(final String type) {
		this.type = type;
		return this;
	}

	public String getCareOf() {
		return careOf;
	}

	public void setCareOf(final String careOf) {
		this.careOf = careOf;
	}

	public Address withCareOf(final String careOf) {
		this.careOf = careOf;
		return this;
	}

	public String getStreet() {
		return street;
	}

	public void setStreet(final String street) {
		this.street = street;
	}

	public Address withStreet(final String street) {
		this.street = street;
		return this;
	}

	public String getPostalCode() {
		return postalCode;
	}

	public void setPostalCode(final String postalCode) {
		this.postalCode = postalCode;
	}

	public Address withPostalCode(final String postalCode) {
		this.postalCode = postalCode;
		return this;
	}

	public String getCity() {
		return city;
	}

	public void setCity(final String city) {
		this.city = city;
	}

	public Address withCity(final String city) {
		this.city = city;
		return this;
	}

	public String getCountry() {
		return country;
	}

	public void setCountry(final String country) {
		this.country = country;
	}

	public Address withCountry(final String country) {
		this.country = country;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (o == null || getClass() != o.getClass()) {
			return false;
		}
		final var that = (Address) o;
		return Objects.equals(type, that.type)
			&& Objects.equals(careOf, that.careOf)
			&& Objects.equals(street, that.street)
			&& Objects.equals(postalCode, that.postalCode)
			&& Objects.equals(city, that.city)
			&& Objects.equals(country, that.country);
	}

	@Override
	public int hashCode() {
		return Objects.hash(type, careOf, street, postalCode, city, country);
	}

	@Override
	public String toString() {
		return "Address{"
			+ "type='" + type + '\''
			+ ", careOf='" + careOf + '\''
			+ ", street='" + street + '\''
			+ ", postalCode='" + postalCode + '\''
			+ ", city='" + city + '\''
			+ ", country='" + country + '\''
			+ '}';
	}
}
