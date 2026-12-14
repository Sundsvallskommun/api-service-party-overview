package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;

@Schema(description = "A company's details from LegalEntity, which gets them from Bolagsverket and Statistics Sweden's business register")
public class EnterpriseProfile {

	@Schema(description = "The legal form by Statistics Sweden")
	private NamedCode legalForm;

	@Schema(description = "The company form by Bolagsverket", examples = "Aktiebolag")
	private String companyForm;

	@Schema(description = "The municipality where the company has its registered office. It can differ from the municipality in the path")
	private NamedCode registeredOfficeMunicipality;

	@Schema(description = "When the company was registered", examples = "1989-12-15")
	private LocalDate registered;

	@Schema(description = "When the company was deregistered", examples = "2026-06-30")
	private LocalDate deregistered;

	@Schema(description = "Why the company was deregistered")
	private NamedCode deregistrationReason;

	@ArraySchema(arraySchema = @Schema(description = "The ongoing liquidation, bankruptcy or reconstruction"))
	private List<Proceeding> proceedings;

	@Schema(description = "The number of employees, as a size class, since the exact number is confidential")
	private NamedCode employeeSize;

	@Schema(description = "The revenue, as a size class")
	private NamedCode revenueSize;

	@Schema(description = "The year that the revenue applies to", examples = "2024")
	private Integer revenueYear;

	@Schema(description = "The number of workplaces", examples = "10")
	private Integer workplaceCount;

	@Schema(description = "The description of the business", examples = "Bolaget skall äga och förvalta aktier")
	private String businessDescription;

	@Schema(description = "The registered e-mail address", examples = "info@example.com")
	private String email;

	@Schema(description = "The registered phone number", examples = "060-19 10 00")
	private String phoneNumber;

	@ArraySchema(arraySchema = @Schema(description = """
		The company's SNI codes, worked out from those of its workplaces: the main workplace's first, then the others by the \
		size of the largest workplace that has the code, and then by code. The first code is the company's main business"""))
	private List<SniCode> sniCodes;

	@Schema(description = "When the details were fetched from LegalEntity", examples = "2026-12-01T01:00:00+01:00")
	private OffsetDateTime fetched;

	public static EnterpriseProfile create() {
		return new EnterpriseProfile();
	}

	public NamedCode getLegalForm() {
		return legalForm;
	}

	public void setLegalForm(final NamedCode legalForm) {
		this.legalForm = legalForm;
	}

	public EnterpriseProfile withLegalForm(final NamedCode legalForm) {
		this.legalForm = legalForm;
		return this;
	}

	public String getCompanyForm() {
		return companyForm;
	}

	public void setCompanyForm(final String companyForm) {
		this.companyForm = companyForm;
	}

	public EnterpriseProfile withCompanyForm(final String companyForm) {
		this.companyForm = companyForm;
		return this;
	}

	public NamedCode getRegisteredOfficeMunicipality() {
		return registeredOfficeMunicipality;
	}

	public void setRegisteredOfficeMunicipality(final NamedCode registeredOfficeMunicipality) {
		this.registeredOfficeMunicipality = registeredOfficeMunicipality;
	}

	public EnterpriseProfile withRegisteredOfficeMunicipality(final NamedCode registeredOfficeMunicipality) {
		this.registeredOfficeMunicipality = registeredOfficeMunicipality;
		return this;
	}

	public LocalDate getRegistered() {
		return registered;
	}

	public void setRegistered(final LocalDate registered) {
		this.registered = registered;
	}

	public EnterpriseProfile withRegistered(final LocalDate registered) {
		this.registered = registered;
		return this;
	}

	public LocalDate getDeregistered() {
		return deregistered;
	}

	public void setDeregistered(final LocalDate deregistered) {
		this.deregistered = deregistered;
	}

	public EnterpriseProfile withDeregistered(final LocalDate deregistered) {
		this.deregistered = deregistered;
		return this;
	}

	public NamedCode getDeregistrationReason() {
		return deregistrationReason;
	}

	public void setDeregistrationReason(final NamedCode deregistrationReason) {
		this.deregistrationReason = deregistrationReason;
	}

	public EnterpriseProfile withDeregistrationReason(final NamedCode deregistrationReason) {
		this.deregistrationReason = deregistrationReason;
		return this;
	}

	public List<Proceeding> getProceedings() {
		return proceedings;
	}

	public void setProceedings(final List<Proceeding> proceedings) {
		this.proceedings = proceedings;
	}

	public EnterpriseProfile withProceedings(final List<Proceeding> proceedings) {
		this.proceedings = proceedings;
		return this;
	}

	public NamedCode getEmployeeSize() {
		return employeeSize;
	}

	public void setEmployeeSize(final NamedCode employeeSize) {
		this.employeeSize = employeeSize;
	}

	public EnterpriseProfile withEmployeeSize(final NamedCode employeeSize) {
		this.employeeSize = employeeSize;
		return this;
	}

	public NamedCode getRevenueSize() {
		return revenueSize;
	}

	public void setRevenueSize(final NamedCode revenueSize) {
		this.revenueSize = revenueSize;
	}

	public EnterpriseProfile withRevenueSize(final NamedCode revenueSize) {
		this.revenueSize = revenueSize;
		return this;
	}

	public Integer getRevenueYear() {
		return revenueYear;
	}

	public void setRevenueYear(final Integer revenueYear) {
		this.revenueYear = revenueYear;
	}

	public EnterpriseProfile withRevenueYear(final Integer revenueYear) {
		this.revenueYear = revenueYear;
		return this;
	}

	public Integer getWorkplaceCount() {
		return workplaceCount;
	}

	public void setWorkplaceCount(final Integer workplaceCount) {
		this.workplaceCount = workplaceCount;
	}

	public EnterpriseProfile withWorkplaceCount(final Integer workplaceCount) {
		this.workplaceCount = workplaceCount;
		return this;
	}

	public String getBusinessDescription() {
		return businessDescription;
	}

	public void setBusinessDescription(final String businessDescription) {
		this.businessDescription = businessDescription;
	}

	public EnterpriseProfile withBusinessDescription(final String businessDescription) {
		this.businessDescription = businessDescription;
		return this;
	}

	public String getEmail() {
		return email;
	}

	public void setEmail(final String email) {
		this.email = email;
	}

	public EnterpriseProfile withEmail(final String email) {
		this.email = email;
		return this;
	}

	public String getPhoneNumber() {
		return phoneNumber;
	}

	public void setPhoneNumber(final String phoneNumber) {
		this.phoneNumber = phoneNumber;
	}

	public EnterpriseProfile withPhoneNumber(final String phoneNumber) {
		this.phoneNumber = phoneNumber;
		return this;
	}

	public List<SniCode> getSniCodes() {
		return sniCodes;
	}

	public void setSniCodes(final List<SniCode> sniCodes) {
		this.sniCodes = sniCodes;
	}

	public EnterpriseProfile withSniCodes(final List<SniCode> sniCodes) {
		this.sniCodes = sniCodes;
		return this;
	}

	public OffsetDateTime getFetched() {
		return fetched;
	}

	public void setFetched(final OffsetDateTime fetched) {
		this.fetched = fetched;
	}

	public EnterpriseProfile withFetched(final OffsetDateTime fetched) {
		this.fetched = fetched;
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
		final var that = (EnterpriseProfile) o;
		return Objects.equals(legalForm, that.legalForm)
			&& Objects.equals(companyForm, that.companyForm)
			&& Objects.equals(registeredOfficeMunicipality, that.registeredOfficeMunicipality)
			&& Objects.equals(registered, that.registered)
			&& Objects.equals(deregistered, that.deregistered)
			&& Objects.equals(deregistrationReason, that.deregistrationReason)
			&& Objects.equals(proceedings, that.proceedings)
			&& Objects.equals(employeeSize, that.employeeSize)
			&& Objects.equals(revenueSize, that.revenueSize)
			&& Objects.equals(revenueYear, that.revenueYear)
			&& Objects.equals(workplaceCount, that.workplaceCount)
			&& Objects.equals(businessDescription, that.businessDescription)
			&& Objects.equals(email, that.email)
			&& Objects.equals(phoneNumber, that.phoneNumber)
			&& Objects.equals(sniCodes, that.sniCodes)
			&& Objects.equals(fetched, that.fetched);
	}

	@Override
	public int hashCode() {
		return Objects.hash(legalForm, companyForm, registeredOfficeMunicipality, registered, deregistered, deregistrationReason, proceedings, employeeSize, revenueSize, revenueYear,
			workplaceCount, businessDescription, email, phoneNumber, sniCodes, fetched);
	}

	@Override
	public String toString() {
		return "EnterpriseProfile{"
			+ "legalForm=" + legalForm
			+ ", companyForm='" + companyForm + '\''
			+ ", registeredOfficeMunicipality=" + registeredOfficeMunicipality
			+ ", registered=" + registered
			+ ", deregistered=" + deregistered
			+ ", deregistrationReason=" + deregistrationReason
			+ ", proceedings=" + proceedings
			+ ", employeeSize=" + employeeSize
			+ ", revenueSize=" + revenueSize
			+ ", revenueYear=" + revenueYear
			+ ", workplaceCount=" + workplaceCount
			+ ", businessDescription='" + businessDescription + '\''
			+ ", email='" + email + '\''
			+ ", phoneNumber='" + phoneNumber + '\''
			+ ", sniCodes=" + sniCodes
			+ ", fetched=" + fetched
			+ '}';
	}
}
