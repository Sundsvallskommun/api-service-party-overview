package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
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
 * A job that rebuilds the search index from the database (§6.2).
 */
@Entity
@Table(name = "search_reindex_job",
	indexes = @Index(name = "idx_search_reindex_job_created", columnList = "created"))
public class SearchReindexJobEntity {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	private String id;

	@Enumerated(STRING)
	@Column(name = "status", columnDefinition = "varchar(16)", nullable = false)
	private ReindexJobStatus status;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "heartbeat", nullable = false)
	private OffsetDateTime heartbeat;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "finished")
	private OffsetDateTime finished;

	@Column(name = "created_by", length = 255, nullable = false)
	private String createdBy;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "modified")
	private OffsetDateTime modified;

	public static SearchReindexJobEntity create() {
		return new SearchReindexJobEntity();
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

	public SearchReindexJobEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public ReindexJobStatus getStatus() {
		return status;
	}

	public void setStatus(final ReindexJobStatus status) {
		this.status = status;
	}

	public SearchReindexJobEntity withStatus(final ReindexJobStatus status) {
		this.status = status;
		return this;
	}

	/**
	 * The status as it is seen from the outside: a running job whose heartbeat is older than the time has stopped writing
	 * it, as when its pod died, and is interrupted.
	 *
	 * @param  heartbeatLimit the time that the heartbeat of a running job is to be later than
	 * @return                the saved status, or {@code INTERRUPTED} for a running job whose heartbeat is older
	 */
	public ReindexJobStatus statusAt(final OffsetDateTime heartbeatLimit) {
		return status == ReindexJobStatus.RUNNING && heartbeat.isBefore(heartbeatLimit) ? ReindexJobStatus.INTERRUPTED : status;
	}

	/**
	 * When the job ended, as it is seen from the outside: an interrupted job ended with its last heartbeat, which is also
	 * the {@code finished} that the next job saves on it.
	 *
	 * @param  heartbeatLimit the time that the heartbeat of a running job is to be later than
	 * @return                {@code finished}, the heartbeat of a running job whose heartbeat is older, or null while the
	 *                        job runs
	 */
	public OffsetDateTime endedAt(final OffsetDateTime heartbeatLimit) {
		return statusAt(heartbeatLimit) == ReindexJobStatus.RUNNING ? null : Objects.requireNonNullElse(finished, heartbeat);
	}

	public OffsetDateTime getHeartbeat() {
		return heartbeat;
	}

	public void setHeartbeat(final OffsetDateTime heartbeat) {
		this.heartbeat = heartbeat;
	}

	public SearchReindexJobEntity withHeartbeat(final OffsetDateTime heartbeat) {
		this.heartbeat = heartbeat;
		return this;
	}

	public OffsetDateTime getFinished() {
		return finished;
	}

	public void setFinished(final OffsetDateTime finished) {
		this.finished = finished;
	}

	public SearchReindexJobEntity withFinished(final OffsetDateTime finished) {
		this.finished = finished;
		return this;
	}

	public String getCreatedBy() {
		return createdBy;
	}

	public void setCreatedBy(final String createdBy) {
		this.createdBy = createdBy;
	}

	public SearchReindexJobEntity withCreatedBy(final String createdBy) {
		this.createdBy = createdBy;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public SearchReindexJobEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public OffsetDateTime getModified() {
		return modified;
	}

	public void setModified(final OffsetDateTime modified) {
		this.modified = modified;
	}

	public SearchReindexJobEntity withModified(final OffsetDateTime modified) {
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
		final var that = (SearchReindexJobEntity) o;
		return Objects.equals(id, that.id)
			&& status == that.status
			&& Objects.equals(heartbeat, that.heartbeat)
			&& Objects.equals(finished, that.finished)
			&& Objects.equals(createdBy, that.createdBy)
			&& Objects.equals(created, that.created)
			&& Objects.equals(modified, that.modified);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, status, heartbeat, finished, createdBy, created, modified);
	}

	@Override
	public String toString() {
		return "SearchReindexJobEntity{"
			+ "id='" + id + '\''
			+ ", status=" + status
			+ ", heartbeat=" + heartbeat
			+ ", finished=" + finished
			+ ", createdBy='" + createdBy + '\''
			+ ", created=" + created
			+ ", modified=" + modified
			+ '}';
	}
}
