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
 * The version register: the latest version of each object in each source. A deleted object is kept as a tombstone.
 * A tombstone for {@code CUSTOMER} holds the customer's partyId, so it is kept only for 30 days (§3.4).
 */
@Entity
@Table(name = "source_object",
	uniqueConstraints = @UniqueConstraint(name = "uq_source_object_municipality_id_object_type_object_id_source", columnNames = {
		"municipality_id", "object_type", "object_id", "source"
	}),
	indexes = @Index(name = "idx_source_object_object_type_deleted", columnList = "object_type, deleted"))
public class SourceObjectEntity {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	private String id;

	@Column(name = "municipality_id", length = 8, nullable = false)
	private String municipalityId;

	@Enumerated(STRING)
	@Column(name = "object_type", columnDefinition = "varchar(32)", nullable = false)
	private ObjectType objectType;

	@Column(name = "source", length = 64, nullable = false)
	private String source;

	@Column(name = "object_id", length = 255, nullable = false)
	private String objectId;

	@Column(name = "version", nullable = false)
	private long version;

	@Column(name = "deleted", nullable = false)
	private boolean deleted;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "modified")
	private OffsetDateTime modified;

	public static SourceObjectEntity create() {
		return new SourceObjectEntity();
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

	public SourceObjectEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public String getMunicipalityId() {
		return municipalityId;
	}

	public void setMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
	}

	public SourceObjectEntity withMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
		return this;
	}

	public ObjectType getObjectType() {
		return objectType;
	}

	public void setObjectType(final ObjectType objectType) {
		this.objectType = objectType;
	}

	public SourceObjectEntity withObjectType(final ObjectType objectType) {
		this.objectType = objectType;
		return this;
	}

	public String getSource() {
		return source;
	}

	public void setSource(final String source) {
		this.source = source;
	}

	public SourceObjectEntity withSource(final String source) {
		this.source = source;
		return this;
	}

	public String getObjectId() {
		return objectId;
	}

	public void setObjectId(final String objectId) {
		this.objectId = objectId;
	}

	public SourceObjectEntity withObjectId(final String objectId) {
		this.objectId = objectId;
		return this;
	}

	public long getVersion() {
		return version;
	}

	public void setVersion(final long version) {
		this.version = version;
	}

	public SourceObjectEntity withVersion(final long version) {
		this.version = version;
		return this;
	}

	public boolean isDeleted() {
		return deleted;
	}

	public void setDeleted(final boolean deleted) {
		this.deleted = deleted;
	}

	public SourceObjectEntity withDeleted(final boolean deleted) {
		this.deleted = deleted;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public SourceObjectEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public OffsetDateTime getModified() {
		return modified;
	}

	public void setModified(final OffsetDateTime modified) {
		this.modified = modified;
	}

	public SourceObjectEntity withModified(final OffsetDateTime modified) {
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
		final var that = (SourceObjectEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(municipalityId, that.municipalityId)
			&& Objects.equals(objectType, that.objectType)
			&& Objects.equals(source, that.source)
			&& Objects.equals(objectId, that.objectId)
			&& version == that.version
			&& deleted == that.deleted
			&& Objects.equals(created, that.created)
			&& Objects.equals(modified, that.modified);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, municipalityId, objectType, source, objectId, version, deleted, created, modified);
	}

	@Override
	public String toString() {
		return "SourceObjectEntity{"
			+ "id='" + id + '\''
			+ ", municipalityId='" + municipalityId + '\''
			+ ", objectType=" + objectType
			+ ", source='" + source + '\''
			+ ", objectId='" + objectId + '\''
			+ ", version=" + version
			+ ", deleted=" + deleted
			+ ", created=" + created
			+ ", modified=" + modified
			+ '}';
	}
}
