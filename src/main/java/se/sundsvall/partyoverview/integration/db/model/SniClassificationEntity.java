package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.TimeZoneStorage;

import static jakarta.persistence.EnumType.STRING;
import static jakarta.persistence.FetchType.LAZY;
import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/**
 * A node in the SNI tree, keyed on the code without dots and spaces. The nodes belong to no customer
 * and are never deleted.
 */
@Entity
@Table(name = "sni_classification",
	indexes = @Index(name = "idx_sni_classification_parent_code", columnList = "parent_code"))
public class SniClassificationEntity extends AbstractAssignedIdEntity<String> {

	@Id
	@Column(name = "code", length = 16)
	private String code;

	@Enumerated(STRING)
	@Column(name = "level", columnDefinition = "varchar(16)", nullable = false)
	private SniLevel level;

	@ManyToOne(fetch = LAZY)
	@JoinColumn(name = "parent_code", foreignKey = @ForeignKey(name = "fk_sni_classification_parent_code"))
	private SniClassificationEntity parent;

	@Column(name = "name", length = 255)
	private String name;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "modified")
	private OffsetDateTime modified;

	public static SniClassificationEntity create() {
		return new SniClassificationEntity();
	}

	@PrePersist
	void onCreate() {
		created = now(systemDefault()).truncatedTo(MILLIS);
	}

	@PreUpdate
	void onUpdate() {
		modified = now(systemDefault()).truncatedTo(MILLIS);
	}

	@Override
	public String getId() {
		return getCode();
	}

	public String getCode() {
		return code;
	}

	public void setCode(final String code) {
		this.code = code;
	}

	public SniClassificationEntity withCode(final String code) {
		this.code = code;
		return this;
	}

	public SniLevel getLevel() {
		return level;
	}

	public void setLevel(final SniLevel level) {
		this.level = level;
	}

	public SniClassificationEntity withLevel(final SniLevel level) {
		this.level = level;
		return this;
	}

	public SniClassificationEntity getParent() {
		return parent;
	}

	public void setParent(final SniClassificationEntity parent) {
		this.parent = parent;
	}

	public SniClassificationEntity withParent(final SniClassificationEntity parent) {
		this.parent = parent;
		return this;
	}

	public String getName() {
		return name;
	}

	public void setName(final String name) {
		this.name = name;
	}

	public SniClassificationEntity withName(final String name) {
		this.name = name;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public SniClassificationEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public OffsetDateTime getModified() {
		return modified;
	}

	public void setModified(final OffsetDateTime modified) {
		this.modified = modified;
	}

	public SniClassificationEntity withModified(final OffsetDateTime modified) {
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
		final var that = (SniClassificationEntity) o;
		return Objects.equals(code, that.code)
			&& Objects.equals(level, that.level)
			&& Objects.equals(idOf(parent), idOf(that.parent))
			&& Objects.equals(name, that.name)
			&& Objects.equals(created, that.created)
			&& Objects.equals(modified, that.modified);
	}

	@Override
	public int hashCode() {
		return Objects.hash(code, level, idOf(parent), name, created, modified);
	}

	@Override
	public String toString() {
		return "SniClassificationEntity{"
			+ "code='" + code + '\''
			+ ", level=" + level
			+ ", parent='" + idOf(parent) + '\''
			+ ", name='" + name + '\''
			+ ", created=" + created
			+ ", modified=" + modified
			+ '}';
	}

	private static String idOf(final SniClassificationEntity entity) {
		return entity == null ? null : entity.getCode();
	}
}
