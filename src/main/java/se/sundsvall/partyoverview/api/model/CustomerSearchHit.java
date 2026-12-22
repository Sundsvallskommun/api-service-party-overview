package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Objects;

import static se.sundsvall.partyoverview.api.model.ProtectionDescriptions.CLASSIFIED;
import static se.sundsvall.partyoverview.api.model.ProtectionDescriptions.PROTECTED_NR;
import static se.sundsvall.partyoverview.api.model.ProtectionDescriptions.PROTECTION_LEVEL;

@Schema(description = "A customer that matches a search, with the values in the database when the search was made")
public class CustomerSearchHit {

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

	@Schema(description = """
		True when a contact person of the customer, or of one of the customer's engagements, has the protection level \
		UNKNOWN, SECRECY_MARKING or PROTECTED_REGISTRATION. UNVERIFIED does not count. With a namespace filter, only the \
		contact persons in the namespaces and the global ones count. A hit on a contact person's name can therefore be about \
		a protected person also when the customer itself is not protected""",
		examples = "false")
	private boolean hasProtectedContacts;

	public static CustomerSearchHit create() {
		return new CustomerSearchHit();
	}

	public String getPartyId() {
		return partyId;
	}

	public void setPartyId(final String partyId) {
		this.partyId = partyId;
	}

	public CustomerSearchHit withPartyId(final String partyId) {
		this.partyId = partyId;
		return this;
	}

	public String getPartyType() {
		return partyType;
	}

	public void setPartyType(final String partyType) {
		this.partyType = partyType;
	}

	public CustomerSearchHit withPartyType(final String partyType) {
		this.partyType = partyType;
		return this;
	}

	public String getProtectionLevel() {
		return protectionLevel;
	}

	public void setProtectionLevel(final String protectionLevel) {
		this.protectionLevel = protectionLevel;
	}

	public CustomerSearchHit withProtectionLevel(final String protectionLevel) {
		this.protectionLevel = protectionLevel;
		return this;
	}

	public String getClassified() {
		return classified;
	}

	public void setClassified(final String classified) {
		this.classified = classified;
	}

	public CustomerSearchHit withClassified(final String classified) {
		this.classified = classified;
		return this;
	}

	public String getProtectedNr() {
		return protectedNr;
	}

	public void setProtectedNr(final String protectedNr) {
		this.protectedNr = protectedNr;
	}

	public CustomerSearchHit withProtectedNr(final String protectedNr) {
		this.protectedNr = protectedNr;
		return this;
	}

	public String getName() {
		return name;
	}

	public void setName(final String name) {
		this.name = name;
	}

	public CustomerSearchHit withName(final String name) {
		this.name = name;
		return this;
	}

	public List<Address> getAddresses() {
		return addresses;
	}

	public void setAddresses(final List<Address> addresses) {
		this.addresses = addresses;
	}

	public CustomerSearchHit withAddresses(final List<Address> addresses) {
		this.addresses = addresses;
		return this;
	}

	public boolean isHasProtectedContacts() {
		return hasProtectedContacts;
	}

	public void setHasProtectedContacts(final boolean hasProtectedContacts) {
		this.hasProtectedContacts = hasProtectedContacts;
	}

	public CustomerSearchHit withHasProtectedContacts(final boolean hasProtectedContacts) {
		this.hasProtectedContacts = hasProtectedContacts;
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
		final var that = (CustomerSearchHit) o;
		return hasProtectedContacts == that.hasProtectedContacts
			&& Objects.equals(partyId, that.partyId)
			&& Objects.equals(partyType, that.partyType)
			&& Objects.equals(protectionLevel, that.protectionLevel)
			&& Objects.equals(classified, that.classified)
			&& Objects.equals(protectedNr, that.protectedNr)
			&& Objects.equals(name, that.name)
			&& Objects.equals(addresses, that.addresses);
	}

	@Override
	public int hashCode() {
		return Objects.hash(partyId, partyType, protectionLevel, classified, protectedNr, name, addresses, hasProtectedContacts);
	}

	@Override
	public String toString() {
		return "CustomerSearchHit{"
			+ "partyId='" + partyId + '\''
			+ ", partyType='" + partyType + '\''
			+ ", protectionLevel='" + protectionLevel + '\''
			+ ", classified='" + classified + '\''
			+ ", protectedNr='" + protectedNr + '\''
			+ ", name='" + name + '\''
			+ ", addresses=" + addresses
			+ ", hasProtectedContacts=" + hasProtectedContacts
			+ '}';
	}
}
