package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.TimeZoneStorage;
import org.hibernate.annotations.UuidGenerator;

import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/**
 * The columns that {@code engagement_history} and {@code note_history} have in common. A history row is written once
 * and has no {@code modified}.
 *
 * @param <T> the entity type, which the {@code withX} methods return
 */
@MappedSuperclass
public abstract class AbstractHistoryEntity<T extends AbstractHistoryEntity<T>> {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	private String id;

	@Column(name = "type", length = 64, nullable = false)
	private String type;

	@Column(name = "description", length = 1024)
	private String description;

	@Column(name = "performed_by_type", length = 32)
	private String performedByType;

	@Column(name = "performed_by", length = 255)
	private String performedBy;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "occurred", nullable = false)
	private OffsetDateTime occurred;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	/**
	 * @return this entity, as its own type
	 */
	protected abstract T self();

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

	public T withId(final String id) {
		this.id = id;
		return self();
	}

	public String getType() {
		return type;
	}

	public void setType(final String type) {
		this.type = type;
	}

	public T withType(final String type) {
		this.type = type;
		return self();
	}

	public String getDescription() {
		return description;
	}

	public void setDescription(final String description) {
		this.description = description;
	}

	public T withDescription(final String description) {
		this.description = description;
		return self();
	}

	public String getPerformedByType() {
		return performedByType;
	}

	public void setPerformedByType(final String performedByType) {
		this.performedByType = performedByType;
	}

	public T withPerformedByType(final String performedByType) {
		this.performedByType = performedByType;
		return self();
	}

	public String getPerformedBy() {
		return performedBy;
	}

	public void setPerformedBy(final String performedBy) {
		this.performedBy = performedBy;
	}

	public T withPerformedBy(final String performedBy) {
		this.performedBy = performedBy;
		return self();
	}

	public OffsetDateTime getOccurred() {
		return occurred;
	}

	public void setOccurred(final OffsetDateTime occurred) {
		this.occurred = occurred;
	}

	public T withOccurred(final OffsetDateTime occurred) {
		this.occurred = occurred;
		return self();
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public T withCreated(final OffsetDateTime created) {
		this.created = created;
		return self();
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (o == null || getClass() != o.getClass()) {
			return false;
		}
		final var that = (AbstractHistoryEntity<?>) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(type, that.type)
			&& Objects.equals(description, that.description)
			&& Objects.equals(performedByType, that.performedByType)
			&& Objects.equals(performedBy, that.performedBy)
			&& Objects.equals(occurred, that.occurred)
			&& Objects.equals(created, that.created);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, type, description, performedByType, performedBy, occurred, created);
	}
}
