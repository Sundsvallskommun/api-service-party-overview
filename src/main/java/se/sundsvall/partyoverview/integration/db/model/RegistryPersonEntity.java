package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.TimeZoneStorage;
import org.hibernate.annotations.UuidGenerator;

import static jakarta.persistence.EnumType.STRING;
import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/**
 * The population register's status for a person that a customer or a contact row points at with
 * {@code registry_party_id}, one row per person in all municipalities.
 */
@Entity
@Table(name = "registry_person",
	uniqueConstraints = @UniqueConstraint(name = "uq_registry_person_party_id", columnNames = "party_id"),
	indexes = @Index(name = "idx_registry_person_checked_created", columnList = "checked, created"))
public class RegistryPersonEntity {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	private String id;

	@Column(name = "party_id", length = 36, nullable = false)
	private String partyId;

	@Column(name = "municipality_id", length = 8, nullable = false)
	private String municipalityId;

	@Enumerated(STRING)
	@Column(name = "protection", columnDefinition = "varchar(32)", nullable = false)
	private ProtectionLevel protection;

	@Column(name = "classified", length = 32)
	private String classified;

	@Column(name = "protected_nr", length = 32)
	private String protectedNr;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "checked")
	private OffsetDateTime checked;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "modified")
	private OffsetDateTime modified;

	public static RegistryPersonEntity create() {
		return new RegistryPersonEntity();
	}

	@PrePersist
	void onCreate() {
		created = now(systemDefault()).truncatedTo(MILLIS);
	}

	@PreUpdate
	void onUpdate() {
		modified = now(systemDefault()).truncatedTo(MILLIS);
	}

	public String getId() {
		return id;
	}

	public void setId(final String id) {
		this.id = id;
	}

	public RegistryPersonEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public String getPartyId() {
		return partyId;
	}

	public void setPartyId(final String partyId) {
		this.partyId = partyId;
	}

	public RegistryPersonEntity withPartyId(final String partyId) {
		this.partyId = partyId;
		return this;
	}

	public String getMunicipalityId() {
		return municipalityId;
	}

	public void setMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
	}

	public RegistryPersonEntity withMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
		return this;
	}

	public ProtectionLevel getProtection() {
		return protection;
	}

	public void setProtection(final ProtectionLevel protection) {
		this.protection = protection;
	}

	public RegistryPersonEntity withProtection(final ProtectionLevel protection) {
		this.protection = protection;
		return this;
	}

	public String getClassified() {
		return classified;
	}

	public void setClassified(final String classified) {
		this.classified = classified;
	}

	public RegistryPersonEntity withClassified(final String classified) {
		this.classified = classified;
		return this;
	}

	public String getProtectedNr() {
		return protectedNr;
	}

	public void setProtectedNr(final String protectedNr) {
		this.protectedNr = protectedNr;
	}

	public RegistryPersonEntity withProtectedNr(final String protectedNr) {
		this.protectedNr = protectedNr;
		return this;
	}

	public OffsetDateTime getChecked() {
		return checked;
	}

	public void setChecked(final OffsetDateTime checked) {
		this.checked = checked;
	}

	public RegistryPersonEntity withChecked(final OffsetDateTime checked) {
		this.checked = checked;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public RegistryPersonEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public OffsetDateTime getModified() {
		return modified;
	}

	public void setModified(final OffsetDateTime modified) {
		this.modified = modified;
	}

	public RegistryPersonEntity withModified(final OffsetDateTime modified) {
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
		final var that = (RegistryPersonEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(partyId, that.partyId)
			&& Objects.equals(municipalityId, that.municipalityId)
			&& Objects.equals(protection, that.protection)
			&& Objects.equals(classified, that.classified)
			&& Objects.equals(protectedNr, that.protectedNr)
			&& Objects.equals(checked, that.checked)
			&& Objects.equals(created, that.created)
			&& Objects.equals(modified, that.modified);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, partyId, municipalityId, protection, classified, protectedNr, checked, created, modified);
	}

	@Override
	public String toString() {
		return "RegistryPersonEntity{"
			+ "id='" + id + '\''
			+ ", partyId='" + partyId + '\''
			+ ", municipalityId='" + municipalityId + '\''
			+ ", protection=" + protection
			+ ", classified='" + classified + '\''
			+ ", protectedNr='" + protectedNr + '\''
			+ ", checked=" + checked
			+ ", created=" + created
			+ ", modified=" + modified
			+ '}';
	}
}
