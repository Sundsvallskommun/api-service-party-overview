package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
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
 * One of the customer's roles in the object, one row per role. The rows are replaced as a whole and
 * never updated.
 */
@Entity
@Table(name = "engagement_role")
public class EngagementRoleEntity {

	@EmbeddedId
	private EngagementRoleId id = new EngagementRoleId();

	@MapsId("engagementId")
	@ManyToOne(fetch = LAZY, optional = false)
	@JoinColumn(name = "engagement_id", columnDefinition = "varchar(36)", foreignKey = @ForeignKey(name = "fk_engagement_role_engagement_id"))
	@OnDelete(action = CASCADE)
	private EngagementEntity engagement;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	public static EngagementRoleEntity create() {
		return new EngagementRoleEntity();
	}

	@PrePersist
	void onCreate() {
		created = now(systemDefault()).truncatedTo(MILLIS);
	}

	public EngagementRoleId getId() {
		return id;
	}

	public void setId(final EngagementRoleId id) {
		this.id = id;
	}

	public EngagementRoleEntity withId(final EngagementRoleId id) {
		this.id = id;
		return this;
	}

	public EngagementEntity getEngagement() {
		return engagement;
	}

	public void setEngagement(final EngagementEntity engagement) {
		this.engagement = engagement;
	}

	public EngagementRoleEntity withEngagement(final EngagementEntity engagement) {
		this.engagement = engagement;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public EngagementRoleEntity withCreated(final OffsetDateTime created) {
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
		final var that = (EngagementRoleEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(idOf(engagement), idOf(that.engagement))
			&& Objects.equals(created, that.created);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, idOf(engagement), created);
	}

	@Override
	public String toString() {
		return "EngagementRoleEntity{"
			+ "id=" + id
			+ ", engagement='" + idOf(engagement) + '\''
			+ ", created=" + created
			+ '}';
	}

	private static String idOf(final EngagementEntity entity) {
		return entity == null ? null : entity.getId();
	}
}
