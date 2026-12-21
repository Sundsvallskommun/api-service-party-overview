package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.TimeZoneStorage;

import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/**
 * A customer to index again or to remove from the search index. Several marks of the same customer
 * are merged into one row.
 */
@Entity
@Table(name = "search_index_queue",
	indexes = @Index(name = "idx_search_index_queue_prioritized_created_attempts", columnList = "prioritized, created, attempts"))
public class SearchIndexQueueEntity extends AbstractAssignedIdEntity<String> {

	@Id
	@Column(name = "customer_id", length = 36)
	private String customerId;

	@Column(name = "version", nullable = false)
	private long version;

	@ColumnDefault("0")
	@Column(name = "attempts", nullable = false)
	private int attempts;

	@Column(name = "prioritized", nullable = false)
	private boolean prioritized;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	public static SearchIndexQueueEntity create() {
		return new SearchIndexQueueEntity();
	}

	@PrePersist
	void onCreate() {
		created = now(systemDefault()).truncatedTo(MILLIS);
	}

	@Override
	public String getId() {
		return getCustomerId();
	}

	public String getCustomerId() {
		return customerId;
	}

	public void setCustomerId(final String customerId) {
		this.customerId = customerId;
	}

	public SearchIndexQueueEntity withCustomerId(final String customerId) {
		this.customerId = customerId;
		return this;
	}

	public long getVersion() {
		return version;
	}

	public void setVersion(final long version) {
		this.version = version;
	}

	public SearchIndexQueueEntity withVersion(final long version) {
		this.version = version;
		return this;
	}

	public int getAttempts() {
		return attempts;
	}

	public void setAttempts(final int attempts) {
		this.attempts = attempts;
	}

	public SearchIndexQueueEntity withAttempts(final int attempts) {
		this.attempts = attempts;
		return this;
	}

	public boolean isPrioritized() {
		return prioritized;
	}

	public void setPrioritized(final boolean prioritized) {
		this.prioritized = prioritized;
	}

	public SearchIndexQueueEntity withPrioritized(final boolean prioritized) {
		this.prioritized = prioritized;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public SearchIndexQueueEntity withCreated(final OffsetDateTime created) {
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
		final var that = (SearchIndexQueueEntity) o;
		return Objects.equals(customerId, that.customerId)
			&& version == that.version
			&& attempts == that.attempts
			&& prioritized == that.prioritized
			&& Objects.equals(created, that.created);
	}

	@Override
	public int hashCode() {
		return Objects.hash(customerId, version, attempts, prioritized, created);
	}

	@Override
	public String toString() {
		return "SearchIndexQueueEntity{"
			+ "customerId='" + customerId + '\''
			+ ", version=" + version
			+ ", attempts=" + attempts
			+ ", prioritized=" + prioritized
			+ ", created=" + created
			+ '}';
	}
}
