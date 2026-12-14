package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Objects;

import static se.sundsvall.partyoverview.api.model.ProtectionDescriptions.CLASSIFIED;
import static se.sundsvall.partyoverview.api.model.ProtectionDescriptions.PROTECTED_NR;
import static se.sundsvall.partyoverview.api.model.ProtectionDescriptions.PROTECTION_LEVEL;

@Schema(description = "A customer, a private person or an enterprise, with its own details and nothing from its engagements")
public class Customer {

	@Schema(description = "The customer's partyId", examples = "81471222-5798-11e9-ae24-57fa13b361e1")
	private String partyId;

	@Schema(description = "The kind of party", examples = "PRIVATE", allowableValues = {
		"PRIVATE", "ENTERPRISE"
	})
	private String partyType;

	@Schema(description = PROTECTION_LEVEL, examples = "NONE", allowableValues = {
		"NONE", "UNVERIFIED", "UNKNOWN", "SECRECY_MARKING", "PROTECTED_REGISTRATION"
	})
	private String protectionLevel;

	@Schema(description = CLASSIFIED, examples = "J")
	private String classified;

	@Schema(description = PROTECTED_NR, examples = "J")
	private String protectedNr;

	@Schema(description = "The customer's name", examples = "Anna Andersson")
	private String name;

	@ArraySchema(arraySchema = @Schema(description = """
		All the customer's addresses, in the order POSTAL_ADDRESS, VISITING_ADDRESS, INVOICE_ADDRESS, \
		POPULATION_REGISTRATION_ADDRESS and SEPARATE_ADDRESS, and within a type by street"""))
	private List<Address> addresses;

	@ArraySchema(arraySchema = @Schema(description = """
		The customer's own contact details, from CUSTOMER messages, by the namespace filter. A channel with the same type and \
		value is shown once, and phone numbers are compared without everything but the digits, with +46 and 0046 as 0. The \
		contact details in the engagements are only on the engagements"""))
	private List<ContactChannel> contactChannels;

	@ArraySchema(arraySchema = @Schema(description = """
		The customer's own contact persons, by the namespace filter: a company's officers from LegalEntity and the contact \
		persons added to the customer. The contact persons in the engagements are only on the engagements"""))
	private List<ContactPerson> contactPersons;

	@Schema(description = "The company's details from LegalEntity. Missing for a private customer and for a company that has no details yet")
	private EnterpriseProfile enterpriseProfile;

	public static Customer create() {
		return new Customer();
	}

	public String getPartyId() {
		return partyId;
	}

	public void setPartyId(final String partyId) {
		this.partyId = partyId;
	}

	public Customer withPartyId(final String partyId) {
		this.partyId = partyId;
		return this;
	}

	public String getPartyType() {
		return partyType;
	}

	public void setPartyType(final String partyType) {
		this.partyType = partyType;
	}

	public Customer withPartyType(final String partyType) {
		this.partyType = partyType;
		return this;
	}

	public String getProtectionLevel() {
		return protectionLevel;
	}

	public void setProtectionLevel(final String protectionLevel) {
		this.protectionLevel = protectionLevel;
	}

	public Customer withProtectionLevel(final String protectionLevel) {
		this.protectionLevel = protectionLevel;
		return this;
	}

	public String getClassified() {
		return classified;
	}

	public void setClassified(final String classified) {
		this.classified = classified;
	}

	public Customer withClassified(final String classified) {
		this.classified = classified;
		return this;
	}

	public String getProtectedNr() {
		return protectedNr;
	}

	public void setProtectedNr(final String protectedNr) {
		this.protectedNr = protectedNr;
	}

	public Customer withProtectedNr(final String protectedNr) {
		this.protectedNr = protectedNr;
		return this;
	}

	public String getName() {
		return name;
	}

	public void setName(final String name) {
		this.name = name;
	}

	public Customer withName(final String name) {
		this.name = name;
		return this;
	}

	public List<Address> getAddresses() {
		return addresses;
	}

	public void setAddresses(final List<Address> addresses) {
		this.addresses = addresses;
	}

	public Customer withAddresses(final List<Address> addresses) {
		this.addresses = addresses;
		return this;
	}

	public List<ContactChannel> getContactChannels() {
		return contactChannels;
	}

	public void setContactChannels(final List<ContactChannel> contactChannels) {
		this.contactChannels = contactChannels;
	}

	public Customer withContactChannels(final List<ContactChannel> contactChannels) {
		this.contactChannels = contactChannels;
		return this;
	}

	public List<ContactPerson> getContactPersons() {
		return contactPersons;
	}

	public void setContactPersons(final List<ContactPerson> contactPersons) {
		this.contactPersons = contactPersons;
	}

	public Customer withContactPersons(final List<ContactPerson> contactPersons) {
		this.contactPersons = contactPersons;
		return this;
	}

	public EnterpriseProfile getEnterpriseProfile() {
		return enterpriseProfile;
	}

	public void setEnterpriseProfile(final EnterpriseProfile enterpriseProfile) {
		this.enterpriseProfile = enterpriseProfile;
	}

	public Customer withEnterpriseProfile(final EnterpriseProfile enterpriseProfile) {
		this.enterpriseProfile = enterpriseProfile;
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
		final var that = (Customer) o;
		return Objects.equals(partyId, that.partyId)
			&& Objects.equals(partyType, that.partyType)
			&& Objects.equals(protectionLevel, that.protectionLevel)
			&& Objects.equals(classified, that.classified)
			&& Objects.equals(protectedNr, that.protectedNr)
			&& Objects.equals(name, that.name)
			&& Objects.equals(addresses, that.addresses)
			&& Objects.equals(contactChannels, that.contactChannels)
			&& Objects.equals(contactPersons, that.contactPersons)
			&& Objects.equals(enterpriseProfile, that.enterpriseProfile);
	}

	@Override
	public int hashCode() {
		return Objects.hash(partyId, partyType, protectionLevel, classified, protectedNr, name, addresses, contactChannels, contactPersons, enterpriseProfile);
	}

	@Override
	public String toString() {
		return "Customer{"
			+ "partyId='" + partyId + '\''
			+ ", partyType='" + partyType + '\''
			+ ", protectionLevel='" + protectionLevel + '\''
			+ ", classified='" + classified + '\''
			+ ", protectedNr='" + protectedNr + '\''
			+ ", name='" + name + '\''
			+ ", addresses=" + addresses
			+ ", contactChannels=" + contactChannels
			+ ", contactPersons=" + contactPersons
			+ ", enterpriseProfile=" + enterpriseProfile
			+ '}';
	}
}
