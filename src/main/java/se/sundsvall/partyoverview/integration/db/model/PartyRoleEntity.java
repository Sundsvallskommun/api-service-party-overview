package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.TimeZoneStorage;
import org.hibernate.annotations.UuidGenerator;

import static jakarta.persistence.EnumType.STRING;
import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/**
 * The classification of a source's role code, which decides who in a message becomes a customer and
 * who becomes a contact person. A classification is unique per municipality, source, namespace and role regardless of
 * case, through the generated columns {@code namespace_key} and {@code role_key}.
 */
@Entity
@Table(name = "party_role",
	uniqueConstraints = @UniqueConstraint(name = "uq_party_role_municipality_id_source_namespace_key_role_key", columnNames = {
		"municipality_id", "source", "namespace_key", "role_key"
	}))
public class PartyRoleEntity {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	private String id;

	@Column(name = "municipality_id", length = 8, nullable = false)
	private String municipalityId;

	@Column(name = "source", length = 64, nullable = false)
	private String source;

	@Column(name = "namespace", length = 32)
	private String namespace;

	@Column(name = "role", length = 64, nullable = false)
	private String role;

	@Generated
	@Column(name = "namespace_key", columnDefinition = "varchar(32) collate utf8mb4_bin as (lower(coalesce(namespace, ''))) persistent", insertable = false, updatable = false)
	private String namespaceKey;

	@Generated
	@Column(name = "role_key", columnDefinition = "varchar(64) collate utf8mb4_bin as (lower(role)) persistent", insertable = false, updatable = false)
	private String roleKey;

	@Enumerated(STRING)
	@Column(name = "classification", columnDefinition = "varchar(32)", nullable = false)
	private RoleClassification classification;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	@Column(name = "created_by", length = 255)
	private String createdBy;

	public static PartyRoleEntity create() {
		return new PartyRoleEntity();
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

	public PartyRoleEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public String getMunicipalityId() {
		return municipalityId;
	}

	public void setMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
	}

	public PartyRoleEntity withMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
		return this;
	}

	public String getSource() {
		return source;
	}

	public void setSource(final String source) {
		this.source = source;
	}

	public PartyRoleEntity withSource(final String source) {
		this.source = source;
		return this;
	}

	public String getNamespace() {
		return namespace;
	}

	public void setNamespace(final String namespace) {
		this.namespace = namespace;
	}

	public PartyRoleEntity withNamespace(final String namespace) {
		this.namespace = namespace;
		return this;
	}

	public String getRole() {
		return role;
	}

	public void setRole(final String role) {
		this.role = role;
	}

	public PartyRoleEntity withRole(final String role) {
		this.role = role;
		return this;
	}

	public String getNamespaceKey() {
		return namespaceKey;
	}

	public String getRoleKey() {
		return roleKey;
	}

	public RoleClassification getClassification() {
		return classification;
	}

	public void setClassification(final RoleClassification classification) {
		this.classification = classification;
	}

	public PartyRoleEntity withClassification(final RoleClassification classification) {
		this.classification = classification;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public PartyRoleEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public String getCreatedBy() {
		return createdBy;
	}

	public void setCreatedBy(final String createdBy) {
		this.createdBy = createdBy;
	}

	public PartyRoleEntity withCreatedBy(final String createdBy) {
		this.createdBy = createdBy;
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
		final var that = (PartyRoleEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(municipalityId, that.municipalityId)
			&& Objects.equals(source, that.source)
			&& Objects.equals(namespace, that.namespace)
			&& Objects.equals(role, that.role)
			&& Objects.equals(classification, that.classification)
			&& Objects.equals(created, that.created)
			&& Objects.equals(createdBy, that.createdBy);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, municipalityId, source, namespace, role, classification, created, createdBy);
	}

	@Override
	public String toString() {
		return "PartyRoleEntity{"
			+ "id='" + id + '\''
			+ ", municipalityId='" + municipalityId + '\''
			+ ", source='" + source + '\''
			+ ", namespace='" + namespace + '\''
			+ ", role='" + role + '\''
			+ ", classification=" + classification
			+ ", created=" + created
			+ ", createdBy='" + createdBy + '\''
			+ '}';
	}
}
