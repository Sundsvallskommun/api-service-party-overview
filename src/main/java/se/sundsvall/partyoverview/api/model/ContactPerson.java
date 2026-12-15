package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Objects;

import static se.sundsvall.partyoverview.api.model.ProtectionDescriptions.CLASSIFIED;
import static se.sundsvall.partyoverview.api.model.ProtectionDescriptions.PROTECTED_NR;
import static se.sundsvall.partyoverview.api.model.ProtectionDescriptions.PROTECTION_LEVEL;

@Schema(description = "A contact person, with its own protection level")
public class ContactPerson {

	@Schema(description = "The namespace of the contact person. Missing for a global contact person", examples = "CONTACTCENTER")
	private String namespace;

	@Schema(description = "The name of the contact person", examples = "Anna Andersson")
	private String name;

	@Schema(description = "The role of the contact person, or an officer's functions", examples = "styrelseledamot, verkställande direktör")
	private String role;

	@ArraySchema(arraySchema = @Schema(description = "The contact person's e-mail addresses and phone numbers"))
	private List<ContactChannel> contactChannels;

	@Schema(description = "The contact person's address")
	private Address address;

	@Schema(description = PROTECTION_LEVEL, examples = "NONE", allowableValues = {
		"NONE", "UNVERIFIED", "UNKNOWN", "SECRECY_MARKING", "PROTECTED_REGISTRATION"
	})
	private String protectionLevel;

	@Schema(description = CLASSIFIED, examples = "J")
	private String classified;

	@Schema(description = PROTECTED_NR, examples = "J")
	private String protectedNr;

	public static ContactPerson create() {
		return new ContactPerson();
	}

	public String getNamespace() {
		return namespace;
	}

	public void setNamespace(final String namespace) {
		this.namespace = namespace;
	}

	public ContactPerson withNamespace(final String namespace) {
		this.namespace = namespace;
		return this;
	}

	public String getName() {
		return name;
	}

	public void setName(final String name) {
		this.name = name;
	}

	public ContactPerson withName(final String name) {
		this.name = name;
		return this;
	}

	public String getRole() {
		return role;
	}

	public void setRole(final String role) {
		this.role = role;
	}

	public ContactPerson withRole(final String role) {
		this.role = role;
		return this;
	}

	public List<ContactChannel> getContactChannels() {
		return contactChannels;
	}

	public void setContactChannels(final List<ContactChannel> contactChannels) {
		this.contactChannels = contactChannels;
	}

	public ContactPerson withContactChannels(final List<ContactChannel> contactChannels) {
		this.contactChannels = contactChannels;
		return this;
	}

	public Address getAddress() {
		return address;
	}

	public void setAddress(final Address address) {
		this.address = address;
	}

	public ContactPerson withAddress(final Address address) {
		this.address = address;
		return this;
	}

	public String getProtectionLevel() {
		return protectionLevel;
	}

	public void setProtectionLevel(final String protectionLevel) {
		this.protectionLevel = protectionLevel;
	}

	public ContactPerson withProtectionLevel(final String protectionLevel) {
		this.protectionLevel = protectionLevel;
		return this;
	}

	public String getClassified() {
		return classified;
	}

	public void setClassified(final String classified) {
		this.classified = classified;
	}

	public ContactPerson withClassified(final String classified) {
		this.classified = classified;
		return this;
	}

	public String getProtectedNr() {
		return protectedNr;
	}

	public void setProtectedNr(final String protectedNr) {
		this.protectedNr = protectedNr;
	}

	public ContactPerson withProtectedNr(final String protectedNr) {
		this.protectedNr = protectedNr;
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
		final var that = (ContactPerson) o;
		return Objects.equals(namespace, that.namespace)
			&& Objects.equals(name, that.name)
			&& Objects.equals(role, that.role)
			&& Objects.equals(contactChannels, that.contactChannels)
			&& Objects.equals(address, that.address)
			&& Objects.equals(protectionLevel, that.protectionLevel)
			&& Objects.equals(classified, that.classified)
			&& Objects.equals(protectedNr, that.protectedNr);
	}

	@Override
	public int hashCode() {
		return Objects.hash(namespace, name, role, contactChannels, address, protectionLevel, classified, protectedNr);
	}

	@Override
	public String toString() {
		return "ContactPerson{"
			+ "namespace='" + namespace + '\''
			+ ", name='" + name + '\''
			+ ", role='" + role + '\''
			+ ", contactChannels=" + contactChannels
			+ ", address=" + address
			+ ", protectionLevel='" + protectionLevel + '\''
			+ ", classified='" + classified + '\''
			+ ", protectedNr='" + protectedNr + '\''
			+ '}';
	}
}
