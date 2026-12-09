package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.Objects;
import org.hibernate.annotations.OnDelete;

import static jakarta.persistence.FetchType.LAZY;
import static org.hibernate.annotations.OnDeleteAction.CASCADE;

/**
 * An activity on an engagement, from the source's message.
 */
@Entity
@Table(name = "engagement_history",
	indexes = @Index(name = "idx_engagement_history_engagement_id_occurred", columnList = "engagement_id, occurred"))
public class EngagementHistoryEntity extends AbstractHistoryEntity<EngagementHistoryEntity> {

	@ManyToOne(fetch = LAZY, optional = false)
	@JoinColumn(name = "engagement_id", nullable = false, foreignKey = @ForeignKey(name = "fk_engagement_history_engagement_id"))
	@OnDelete(action = CASCADE)
	private EngagementEntity engagement;

	public static EngagementHistoryEntity create() {
		return new EngagementHistoryEntity();
	}

	@Override
	protected EngagementHistoryEntity self() {
		return this;
	}

	public EngagementEntity getEngagement() {
		return engagement;
	}

	public void setEngagement(final EngagementEntity engagement) {
		this.engagement = engagement;
	}

	public EngagementHistoryEntity withEngagement(final EngagementEntity engagement) {
		this.engagement = engagement;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (!super.equals(o)) {
			return false;
		}
		final var that = (EngagementHistoryEntity) o;
		return Objects.equals(idOf(engagement), idOf(that.engagement));
	}

	@Override
	public int hashCode() {
		return Objects.hash(super.hashCode(), idOf(engagement));
	}

	@Override
	public String toString() {
		return "EngagementHistoryEntity{"
			+ "id='" + getId() + '\''
			+ ", type='" + getType() + '\''
			+ ", description='" + getDescription() + '\''
			+ ", performedByType='" + getPerformedByType() + '\''
			+ ", performedBy='" + getPerformedBy() + '\''
			+ ", occurred=" + getOccurred()
			+ ", created=" + getCreated()
			+ ", engagement='" + idOf(engagement) + '\''
			+ '}';
	}

	private static String idOf(final EngagementEntity entity) {
		return entity == null ? null : entity.getId();
	}
}
