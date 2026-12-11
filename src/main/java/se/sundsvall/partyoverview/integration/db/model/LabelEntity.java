package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.TimeZoneStorage;
import org.hibernate.annotations.UuidGenerator;

import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/**
 * A label in a municipality's catalogue. A label belongs to no customer. The name is unique per
 * municipality and namespace regardless of case, through the generated columns {@code namespace_key} and
 * {@code name_key}.
 */
@Entity
@Table(name = "label",
	uniqueConstraints = @UniqueConstraint(name = "uq_label_municipality_id_namespace_key_name_key", columnNames = {
		"municipality_id", "namespace_key", "name_key"
	}))
public class LabelEntity {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	private String id;

	@Column(name = "municipality_id", length = 8, nullable = false)
	private String municipalityId;

	@Column(name = "namespace", length = 32)
	private String namespace;

	@Column(name = "name", length = 64, nullable = false)
	private String name;

	@Generated
	@Column(name = "namespace_key", columnDefinition = "varchar(32) collate utf8mb4_bin as (lower(coalesce(namespace, ''))) persistent", insertable = false, updatable = false)
	private String namespaceKey;

	@Generated
	@Column(name = "name_key", columnDefinition = "varchar(64) collate utf8mb4_bin as (lower(name)) persistent", insertable = false, updatable = false)
	private String nameKey;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	@Column(name = "created_by", length = 255, nullable = false)
	private String createdBy;

	public static LabelEntity create() {
		return new LabelEntity();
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

	public LabelEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public String getMunicipalityId() {
		return municipalityId;
	}

	public void setMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
	}

	public LabelEntity withMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
		return this;
	}

	public String getNamespace() {
		return namespace;
	}

	public void setNamespace(final String namespace) {
		this.namespace = namespace;
	}

	public LabelEntity withNamespace(final String namespace) {
		this.namespace = namespace;
		return this;
	}

	public String getName() {
		return name;
	}

	public void setName(final String name) {
		this.name = name;
	}

	public LabelEntity withName(final String name) {
		this.name = name;
		return this;
	}

	public String getNamespaceKey() {
		return namespaceKey;
	}

	public String getNameKey() {
		return nameKey;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public LabelEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public String getCreatedBy() {
		return createdBy;
	}

	public void setCreatedBy(final String createdBy) {
		this.createdBy = createdBy;
	}

	public LabelEntity withCreatedBy(final String createdBy) {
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
		final var that = (LabelEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(municipalityId, that.municipalityId)
			&& Objects.equals(namespace, that.namespace)
			&& Objects.equals(name, that.name)
			&& Objects.equals(created, that.created)
			&& Objects.equals(createdBy, that.createdBy);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, municipalityId, namespace, name, created, createdBy);
	}

	@Override
	public String toString() {
		return "LabelEntity{"
			+ "id='" + id + '\''
			+ ", municipalityId='" + municipalityId + '\''
			+ ", namespace='" + namespace + '\''
			+ ", name='" + name + '\''
			+ ", created=" + created
			+ ", createdBy='" + createdBy + '\''
			+ '}';
	}
}
