package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.TimeZoneStorage;
import org.hibernate.annotations.UuidGenerator;

import static jakarta.persistence.FetchType.LAZY;
import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.hibernate.annotations.OnDeleteAction.CASCADE;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/**
 * One of a company's workplaces, in the order LegalEntity gives them.
 */
@Entity
@Table(name = "enterprise_workplace",
	uniqueConstraints = @UniqueConstraint(name = "uq_enterprise_workplace_customer_id_ordinal", columnNames = {
		"customer_id", "ordinal"
	}))
public class EnterpriseWorkplaceEntity {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	private String id;

	@ManyToOne(fetch = LAZY, optional = false)
	@JoinColumn(name = "customer_id", nullable = false, foreignKey = @ForeignKey(name = "fk_enterprise_workplace_customer_id"))
	@OnDelete(action = CASCADE)
	private EnterpriseProfileEntity profile;

	@Column(name = "cfar_number", length = 16)
	private String cfarNumber;

	@Column(name = "name", length = 255)
	private String name;

	@Column(name = "ordinal", nullable = false)
	private int ordinal;

	@Column(name = "main_workplace", nullable = false)
	private boolean mainWorkplace;

	@Column(name = "employee_size_code", length = 8)
	private String employeeSizeCode;

	@Column(name = "employee_size_name", length = 64)
	private String employeeSizeName;

	@Column(name = "phone_number", length = 255)
	private String phoneNumber;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	public static EnterpriseWorkplaceEntity create() {
		return new EnterpriseWorkplaceEntity();
	}

	@PrePersist
	void onCreate() {
		created = now(systemDefault()).truncatedTo(MILLIS);
	}

	public String getId() {
		return id;
	}

	public void setId(final String id) {
		this.id = id;
	}

	public EnterpriseWorkplaceEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public EnterpriseProfileEntity getProfile() {
		return profile;
	}

	public void setProfile(final EnterpriseProfileEntity profile) {
		this.profile = profile;
	}

	public EnterpriseWorkplaceEntity withProfile(final EnterpriseProfileEntity profile) {
		this.profile = profile;
		return this;
	}

	public String getCfarNumber() {
		return cfarNumber;
	}

	public void setCfarNumber(final String cfarNumber) {
		this.cfarNumber = cfarNumber;
	}

	public EnterpriseWorkplaceEntity withCfarNumber(final String cfarNumber) {
		this.cfarNumber = cfarNumber;
		return this;
	}

	public String getName() {
		return name;
	}

	public void setName(final String name) {
		this.name = name;
	}

	public EnterpriseWorkplaceEntity withName(final String name) {
		this.name = name;
		return this;
	}

	public int getOrdinal() {
		return ordinal;
	}

	public void setOrdinal(final int ordinal) {
		this.ordinal = ordinal;
	}

	public EnterpriseWorkplaceEntity withOrdinal(final int ordinal) {
		this.ordinal = ordinal;
		return this;
	}

	public boolean isMainWorkplace() {
		return mainWorkplace;
	}

	public void setMainWorkplace(final boolean mainWorkplace) {
		this.mainWorkplace = mainWorkplace;
	}

	public EnterpriseWorkplaceEntity withMainWorkplace(final boolean mainWorkplace) {
		this.mainWorkplace = mainWorkplace;
		return this;
	}

	public String getEmployeeSizeCode() {
		return employeeSizeCode;
	}

	public void setEmployeeSizeCode(final String employeeSizeCode) {
		this.employeeSizeCode = employeeSizeCode;
	}

	public EnterpriseWorkplaceEntity withEmployeeSizeCode(final String employeeSizeCode) {
		this.employeeSizeCode = employeeSizeCode;
		return this;
	}

	public String getEmployeeSizeName() {
		return employeeSizeName;
	}

	public void setEmployeeSizeName(final String employeeSizeName) {
		this.employeeSizeName = employeeSizeName;
	}

	public EnterpriseWorkplaceEntity withEmployeeSizeName(final String employeeSizeName) {
		this.employeeSizeName = employeeSizeName;
		return this;
	}

	public String getPhoneNumber() {
		return phoneNumber;
	}

	public void setPhoneNumber(final String phoneNumber) {
		this.phoneNumber = phoneNumber;
	}

	public EnterpriseWorkplaceEntity withPhoneNumber(final String phoneNumber) {
		this.phoneNumber = phoneNumber;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public EnterpriseWorkplaceEntity withCreated(final OffsetDateTime created) {
		this.created = created;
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
		final var that = (EnterpriseWorkplaceEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(idOf(profile), idOf(that.profile))
			&& Objects.equals(cfarNumber, that.cfarNumber)
			&& Objects.equals(name, that.name)
			&& ordinal == that.ordinal
			&& mainWorkplace == that.mainWorkplace
			&& Objects.equals(employeeSizeCode, that.employeeSizeCode)
			&& Objects.equals(employeeSizeName, that.employeeSizeName)
			&& Objects.equals(phoneNumber, that.phoneNumber)
			&& Objects.equals(created, that.created);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, idOf(profile), cfarNumber, name, ordinal, mainWorkplace, employeeSizeCode, employeeSizeName, phoneNumber, created);
	}

	@Override
	public String toString() {
		return "EnterpriseWorkplaceEntity{"
			+ "id='" + id + '\''
			+ ", profile='" + idOf(profile) + '\''
			+ ", cfarNumber='" + cfarNumber + '\''
			+ ", name='" + name + '\''
			+ ", ordinal=" + ordinal
			+ ", mainWorkplace=" + mainWorkplace
			+ ", employeeSizeCode='" + employeeSizeCode + '\''
			+ ", employeeSizeName='" + employeeSizeName + '\''
			+ ", phoneNumber='" + phoneNumber + '\''
			+ ", created=" + created
			+ '}';
	}

	private static String idOf(final EnterpriseProfileEntity entity) {
		return entity == null ? null : entity.getCustomerId();
	}
}
