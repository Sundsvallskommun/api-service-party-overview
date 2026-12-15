package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Objects;

import static se.sundsvall.partyoverview.api.model.ProtectionDescriptions.CUSTOMER_PROTECTION_LEVEL;

@Schema(description = "One of a company's workplaces, from LegalEntity")
public class Workplace {

	@Schema(description = "Statistics Sweden's number for the workplace", examples = "31107162")
	private String cfarNumber;

	@Schema(description = "The name of the workplace", examples = "SCA-HÄLSAN")
	private String name;

	@Schema(description = "True for the company's main workplace", examples = "true")
	private boolean mainWorkplace;

	@ArraySchema(arraySchema = @Schema(description = "The workplace's postal address and visiting address"))
	private List<Address> addresses;

	@Schema(description = "The workplace's phone number", examples = "060194100")
	private String phoneNumber;

	@Schema(description = CUSTOMER_PROTECTION_LEVEL, examples = "NONE", allowableValues = {
		"NONE", "UNVERIFIED", "UNKNOWN", "SECRECY_MARKING", "PROTECTED_REGISTRATION"
	})
	private String protectionLevel;

	@Schema(description = "The number of employees at the workplace, as a size class")
	private NamedCode employeeSize;

	@ArraySchema(arraySchema = @Schema(description = "The workplace's SNI codes, in LegalEntity's order"))
	private List<SniCode> sniCodes;

	public static Workplace create() {
		return new Workplace();
	}

	public String getCfarNumber() {
		return cfarNumber;
	}

	public void setCfarNumber(final String cfarNumber) {
		this.cfarNumber = cfarNumber;
	}

	public Workplace withCfarNumber(final String cfarNumber) {
		this.cfarNumber = cfarNumber;
		return this;
	}

	public String getName() {
		return name;
	}

	public void setName(final String name) {
		this.name = name;
	}

	public Workplace withName(final String name) {
		this.name = name;
		return this;
	}

	public boolean isMainWorkplace() {
		return mainWorkplace;
	}

	public void setMainWorkplace(final boolean mainWorkplace) {
		this.mainWorkplace = mainWorkplace;
	}

	public Workplace withMainWorkplace(final boolean mainWorkplace) {
		this.mainWorkplace = mainWorkplace;
		return this;
	}

	public List<Address> getAddresses() {
		return addresses;
	}

	public void setAddresses(final List<Address> addresses) {
		this.addresses = addresses;
	}

	public Workplace withAddresses(final List<Address> addresses) {
		this.addresses = addresses;
		return this;
	}

	public String getPhoneNumber() {
		return phoneNumber;
	}

	public void setPhoneNumber(final String phoneNumber) {
		this.phoneNumber = phoneNumber;
	}

	public Workplace withPhoneNumber(final String phoneNumber) {
		this.phoneNumber = phoneNumber;
		return this;
	}

	public String getProtectionLevel() {
		return protectionLevel;
	}

	public void setProtectionLevel(final String protectionLevel) {
		this.protectionLevel = protectionLevel;
	}

	public Workplace withProtectionLevel(final String protectionLevel) {
		this.protectionLevel = protectionLevel;
		return this;
	}

	public NamedCode getEmployeeSize() {
		return employeeSize;
	}

	public void setEmployeeSize(final NamedCode employeeSize) {
		this.employeeSize = employeeSize;
	}

	public Workplace withEmployeeSize(final NamedCode employeeSize) {
		this.employeeSize = employeeSize;
		return this;
	}

	public List<SniCode> getSniCodes() {
		return sniCodes;
	}

	public void setSniCodes(final List<SniCode> sniCodes) {
		this.sniCodes = sniCodes;
	}

	public Workplace withSniCodes(final List<SniCode> sniCodes) {
		this.sniCodes = sniCodes;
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
		final var that = (Workplace) o;
		return mainWorkplace == that.mainWorkplace
			&& Objects.equals(cfarNumber, that.cfarNumber)
			&& Objects.equals(name, that.name)
			&& Objects.equals(addresses, that.addresses)
			&& Objects.equals(phoneNumber, that.phoneNumber)
			&& Objects.equals(protectionLevel, that.protectionLevel)
			&& Objects.equals(employeeSize, that.employeeSize)
			&& Objects.equals(sniCodes, that.sniCodes);
	}

	@Override
	public int hashCode() {
		return Objects.hash(cfarNumber, name, mainWorkplace, addresses, phoneNumber, protectionLevel, employeeSize, sniCodes);
	}

	@Override
	public String toString() {
		return "Workplace{"
			+ "cfarNumber='" + cfarNumber + '\''
			+ ", name='" + name + '\''
			+ ", mainWorkplace=" + mainWorkplace
			+ ", addresses=" + addresses
			+ ", phoneNumber='" + phoneNumber + '\''
			+ ", protectionLevel='" + protectionLevel + '\''
			+ ", employeeSize=" + employeeSize
			+ ", sniCodes=" + sniCodes
			+ '}';
	}
}
