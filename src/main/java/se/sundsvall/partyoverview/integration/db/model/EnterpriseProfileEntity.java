package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.TimeZoneStorage;

import static jakarta.persistence.FetchType.LAZY;
import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.hibernate.annotations.OnDeleteAction.CASCADE;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/**
 * A company's details from LegalEntity, at most one per enterprise customer. The customer's id is also
 * the profile's id.
 */
@Entity
@Table(name = "enterprise_profile")
public class EnterpriseProfileEntity {

	@Id
	@Column(name = "customer_id", length = 36)
	private String customerId;

	@MapsId
	@OneToOne(fetch = LAZY, optional = false)
	@JoinColumn(name = "customer_id", foreignKey = @ForeignKey(name = "fk_enterprise_profile_customer_id"))
	@OnDelete(action = CASCADE)
	private CustomerEntity customer;

	@Column(name = "legal_form_code", length = 8)
	private String legalFormCode;

	@Column(name = "legal_form_name", length = 255)
	private String legalFormName;

	@Column(name = "company_form", length = 64)
	private String companyForm;

	@Column(name = "registered_office_municipality_code", length = 8)
	private String registeredOfficeMunicipalityCode;

	@Column(name = "registered_office_municipality_name", length = 255)
	private String registeredOfficeMunicipalityName;

	@Column(name = "registered")
	private LocalDate registered;

	@Column(name = "deregistered")
	private LocalDate deregistered;

	@Column(name = "deregistration_reason_code", length = 32)
	private String deregistrationReasonCode;

	@Column(name = "deregistration_reason_name", length = 255)
	private String deregistrationReasonName;

	@Column(name = "employee_size_code", length = 8)
	private String employeeSizeCode;

	@Column(name = "employee_size_name", length = 64)
	private String employeeSizeName;

	@Column(name = "revenue_size_code", length = 8)
	private String revenueSizeCode;

	@Column(name = "revenue_size_name", length = 64)
	private String revenueSizeName;

	@Column(name = "revenue_year")
	private Integer revenueYear;

	@Column(name = "workplace_count")
	private Integer workplaceCount;

	@Column(name = "business_description", columnDefinition = "text")
	private String businessDescription;

	@Column(name = "email", length = 255)
	private String email;

	@Column(name = "phone_number", length = 255)
	private String phoneNumber;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "fetched", nullable = false)
	private OffsetDateTime fetched;

	@Column(name = "content_hash", length = 64, nullable = false)
	private String contentHash;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "modified")
	private OffsetDateTime modified;

	public static EnterpriseProfileEntity create() {
		return new EnterpriseProfileEntity();
	}

	@PrePersist
	void onCreate() {
		created = now(systemDefault()).truncatedTo(MILLIS);
	}

	@PreUpdate
	void onUpdate() {
		modified = now(systemDefault()).truncatedTo(MILLIS);
	}

	public String getCustomerId() {
		return customerId;
	}

	public void setCustomerId(final String customerId) {
		this.customerId = customerId;
	}

	public EnterpriseProfileEntity withCustomerId(final String customerId) {
		this.customerId = customerId;
		return this;
	}

	public CustomerEntity getCustomer() {
		return customer;
	}

	public void setCustomer(final CustomerEntity customer) {
		this.customer = customer;
	}

	public EnterpriseProfileEntity withCustomer(final CustomerEntity customer) {
		this.customer = customer;
		return this;
	}

	public String getLegalFormCode() {
		return legalFormCode;
	}

	public void setLegalFormCode(final String legalFormCode) {
		this.legalFormCode = legalFormCode;
	}

	public EnterpriseProfileEntity withLegalFormCode(final String legalFormCode) {
		this.legalFormCode = legalFormCode;
		return this;
	}

	public String getLegalFormName() {
		return legalFormName;
	}

	public void setLegalFormName(final String legalFormName) {
		this.legalFormName = legalFormName;
	}

	public EnterpriseProfileEntity withLegalFormName(final String legalFormName) {
		this.legalFormName = legalFormName;
		return this;
	}

	public String getCompanyForm() {
		return companyForm;
	}

	public void setCompanyForm(final String companyForm) {
		this.companyForm = companyForm;
	}

	public EnterpriseProfileEntity withCompanyForm(final String companyForm) {
		this.companyForm = companyForm;
		return this;
	}

	public String getRegisteredOfficeMunicipalityCode() {
		return registeredOfficeMunicipalityCode;
	}

	public void setRegisteredOfficeMunicipalityCode(final String registeredOfficeMunicipalityCode) {
		this.registeredOfficeMunicipalityCode = registeredOfficeMunicipalityCode;
	}

	public EnterpriseProfileEntity withRegisteredOfficeMunicipalityCode(final String registeredOfficeMunicipalityCode) {
		this.registeredOfficeMunicipalityCode = registeredOfficeMunicipalityCode;
		return this;
	}

	public String getRegisteredOfficeMunicipalityName() {
		return registeredOfficeMunicipalityName;
	}

	public void setRegisteredOfficeMunicipalityName(final String registeredOfficeMunicipalityName) {
		this.registeredOfficeMunicipalityName = registeredOfficeMunicipalityName;
	}

	public EnterpriseProfileEntity withRegisteredOfficeMunicipalityName(final String registeredOfficeMunicipalityName) {
		this.registeredOfficeMunicipalityName = registeredOfficeMunicipalityName;
		return this;
	}

	public LocalDate getRegistered() {
		return registered;
	}

	public void setRegistered(final LocalDate registered) {
		this.registered = registered;
	}

	public EnterpriseProfileEntity withRegistered(final LocalDate registered) {
		this.registered = registered;
		return this;
	}

	public LocalDate getDeregistered() {
		return deregistered;
	}

	public void setDeregistered(final LocalDate deregistered) {
		this.deregistered = deregistered;
	}

	public EnterpriseProfileEntity withDeregistered(final LocalDate deregistered) {
		this.deregistered = deregistered;
		return this;
	}

	public String getDeregistrationReasonCode() {
		return deregistrationReasonCode;
	}

	public void setDeregistrationReasonCode(final String deregistrationReasonCode) {
		this.deregistrationReasonCode = deregistrationReasonCode;
	}

	public EnterpriseProfileEntity withDeregistrationReasonCode(final String deregistrationReasonCode) {
		this.deregistrationReasonCode = deregistrationReasonCode;
		return this;
	}

	public String getDeregistrationReasonName() {
		return deregistrationReasonName;
	}

	public void setDeregistrationReasonName(final String deregistrationReasonName) {
		this.deregistrationReasonName = deregistrationReasonName;
	}

	public EnterpriseProfileEntity withDeregistrationReasonName(final String deregistrationReasonName) {
		this.deregistrationReasonName = deregistrationReasonName;
		return this;
	}

	public String getEmployeeSizeCode() {
		return employeeSizeCode;
	}

	public void setEmployeeSizeCode(final String employeeSizeCode) {
		this.employeeSizeCode = employeeSizeCode;
	}

	public EnterpriseProfileEntity withEmployeeSizeCode(final String employeeSizeCode) {
		this.employeeSizeCode = employeeSizeCode;
		return this;
	}

	public String getEmployeeSizeName() {
		return employeeSizeName;
	}

	public void setEmployeeSizeName(final String employeeSizeName) {
		this.employeeSizeName = employeeSizeName;
	}

	public EnterpriseProfileEntity withEmployeeSizeName(final String employeeSizeName) {
		this.employeeSizeName = employeeSizeName;
		return this;
	}

	public String getRevenueSizeCode() {
		return revenueSizeCode;
	}

	public void setRevenueSizeCode(final String revenueSizeCode) {
		this.revenueSizeCode = revenueSizeCode;
	}

	public EnterpriseProfileEntity withRevenueSizeCode(final String revenueSizeCode) {
		this.revenueSizeCode = revenueSizeCode;
		return this;
	}

	public String getRevenueSizeName() {
		return revenueSizeName;
	}

	public void setRevenueSizeName(final String revenueSizeName) {
		this.revenueSizeName = revenueSizeName;
	}

	public EnterpriseProfileEntity withRevenueSizeName(final String revenueSizeName) {
		this.revenueSizeName = revenueSizeName;
		return this;
	}

	public Integer getRevenueYear() {
		return revenueYear;
	}

	public void setRevenueYear(final Integer revenueYear) {
		this.revenueYear = revenueYear;
	}

	public EnterpriseProfileEntity withRevenueYear(final Integer revenueYear) {
		this.revenueYear = revenueYear;
		return this;
	}

	public Integer getWorkplaceCount() {
		return workplaceCount;
	}

	public void setWorkplaceCount(final Integer workplaceCount) {
		this.workplaceCount = workplaceCount;
	}

	public EnterpriseProfileEntity withWorkplaceCount(final Integer workplaceCount) {
		this.workplaceCount = workplaceCount;
		return this;
	}

	public String getBusinessDescription() {
		return businessDescription;
	}

	public void setBusinessDescription(final String businessDescription) {
		this.businessDescription = businessDescription;
	}

	public EnterpriseProfileEntity withBusinessDescription(final String businessDescription) {
		this.businessDescription = businessDescription;
		return this;
	}

	public String getEmail() {
		return email;
	}

	public void setEmail(final String email) {
		this.email = email;
	}

	public EnterpriseProfileEntity withEmail(final String email) {
		this.email = email;
		return this;
	}

	public String getPhoneNumber() {
		return phoneNumber;
	}

	public void setPhoneNumber(final String phoneNumber) {
		this.phoneNumber = phoneNumber;
	}

	public EnterpriseProfileEntity withPhoneNumber(final String phoneNumber) {
		this.phoneNumber = phoneNumber;
		return this;
	}

	public OffsetDateTime getFetched() {
		return fetched;
	}

	public void setFetched(final OffsetDateTime fetched) {
		this.fetched = fetched;
	}

	public EnterpriseProfileEntity withFetched(final OffsetDateTime fetched) {
		this.fetched = fetched;
		return this;
	}

	public String getContentHash() {
		return contentHash;
	}

	public void setContentHash(final String contentHash) {
		this.contentHash = contentHash;
	}

	public EnterpriseProfileEntity withContentHash(final String contentHash) {
		this.contentHash = contentHash;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public EnterpriseProfileEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public OffsetDateTime getModified() {
		return modified;
	}

	public void setModified(final OffsetDateTime modified) {
		this.modified = modified;
	}

	public EnterpriseProfileEntity withModified(final OffsetDateTime modified) {
		this.modified = modified;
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
		final var that = (EnterpriseProfileEntity) o;
		return Objects.equals(customerId, that.customerId)
			&& Objects.equals(idOf(customer), idOf(that.customer))
			&& Objects.equals(legalFormCode, that.legalFormCode)
			&& Objects.equals(legalFormName, that.legalFormName)
			&& Objects.equals(companyForm, that.companyForm)
			&& Objects.equals(registeredOfficeMunicipalityCode, that.registeredOfficeMunicipalityCode)
			&& Objects.equals(registeredOfficeMunicipalityName, that.registeredOfficeMunicipalityName)
			&& Objects.equals(registered, that.registered)
			&& Objects.equals(deregistered, that.deregistered)
			&& Objects.equals(deregistrationReasonCode, that.deregistrationReasonCode)
			&& Objects.equals(deregistrationReasonName, that.deregistrationReasonName)
			&& Objects.equals(employeeSizeCode, that.employeeSizeCode)
			&& Objects.equals(employeeSizeName, that.employeeSizeName)
			&& Objects.equals(revenueSizeCode, that.revenueSizeCode)
			&& Objects.equals(revenueSizeName, that.revenueSizeName)
			&& Objects.equals(revenueYear, that.revenueYear)
			&& Objects.equals(workplaceCount, that.workplaceCount)
			&& Objects.equals(businessDescription, that.businessDescription)
			&& Objects.equals(email, that.email)
			&& Objects.equals(phoneNumber, that.phoneNumber)
			&& Objects.equals(fetched, that.fetched)
			&& Objects.equals(contentHash, that.contentHash)
			&& Objects.equals(created, that.created)
			&& Objects.equals(modified, that.modified);
	}

	@Override
	public int hashCode() {
		return Objects.hash(customerId, idOf(customer), legalFormCode, legalFormName, companyForm, registeredOfficeMunicipalityCode, registeredOfficeMunicipalityName, registered, deregistered, deregistrationReasonCode, deregistrationReasonName,
			employeeSizeCode, employeeSizeName, revenueSizeCode, revenueSizeName, revenueYear, workplaceCount, businessDescription, email, phoneNumber, fetched, contentHash, created, modified);
	}

	@Override
	public String toString() {
		return "EnterpriseProfileEntity{"
			+ "customerId='" + customerId + '\''
			+ ", customer='" + idOf(customer) + '\''
			+ ", legalFormCode='" + legalFormCode + '\''
			+ ", legalFormName='" + legalFormName + '\''
			+ ", companyForm='" + companyForm + '\''
			+ ", registeredOfficeMunicipalityCode='" + registeredOfficeMunicipalityCode + '\''
			+ ", registeredOfficeMunicipalityName='" + registeredOfficeMunicipalityName + '\''
			+ ", registered=" + registered
			+ ", deregistered=" + deregistered
			+ ", deregistrationReasonCode='" + deregistrationReasonCode + '\''
			+ ", deregistrationReasonName='" + deregistrationReasonName + '\''
			+ ", employeeSizeCode='" + employeeSizeCode + '\''
			+ ", employeeSizeName='" + employeeSizeName + '\''
			+ ", revenueSizeCode='" + revenueSizeCode + '\''
			+ ", revenueSizeName='" + revenueSizeName + '\''
			+ ", revenueYear=" + revenueYear
			+ ", workplaceCount=" + workplaceCount
			+ ", businessDescription='" + businessDescription + '\''
			+ ", email='" + email + '\''
			+ ", phoneNumber='" + phoneNumber + '\''
			+ ", fetched=" + fetched
			+ ", contentHash='" + contentHash + '\''
			+ ", created=" + created
			+ ", modified=" + modified
			+ '}';
	}

	private static String idOf(final CustomerEntity entity) {
		return entity == null ? null : entity.getId();
	}
}
