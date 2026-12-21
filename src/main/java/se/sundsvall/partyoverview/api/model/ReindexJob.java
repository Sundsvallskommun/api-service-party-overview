package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.util.Objects;

import static io.swagger.v3.oas.annotations.media.Schema.AccessMode.READ_ONLY;

@Schema(description = "A job that rebuilds the search index from the database")
public class ReindexJob {

	@Schema(description = "The job's id", examples = "7d4c2b1a-3e5f-4a6b-8c7d-9e0f1a2b3c4d", accessMode = READ_ONLY)
	private String id;

	@Schema(description = """
		RUNNING while the index is rebuilt, COMPLETED when it is done, also when some customers could not be indexed, \
		FAILED when an error stopped it, and INTERRUPTED when it stopped without finishing, as when its pod died""",
		examples = "RUNNING",
		allowableValues = {
			"RUNNING", "COMPLETED", "FAILED", "INTERRUPTED"
		},
		accessMode = READ_ONLY)
	private String status;

	@Schema(description = "When the job started", examples = "2026-12-18T10:15:30.123+01:00", accessMode = READ_ONLY)
	private OffsetDateTime created;

	@Schema(description = "The caller that started the job, from X-Sent-By", examples = "joe01doe", accessMode = READ_ONLY)
	private String createdBy;

	@Schema(description = "When the job ended. For an interrupted job, the last time it was known to run. Missing while the job runs",
		examples = "2026-12-18T10:19:02.456+01:00",
		accessMode = READ_ONLY)
	private OffsetDateTime finished;

	public static ReindexJob create() {
		return new ReindexJob();
	}

	public String getId() {
		return id;
	}

	public void setId(final String id) {
		this.id = id;
	}

	public ReindexJob withId(final String id) {
		this.id = id;
		return this;
	}

	public String getStatus() {
		return status;
	}

	public void setStatus(final String status) {
		this.status = status;
	}

	public ReindexJob withStatus(final String status) {
		this.status = status;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public ReindexJob withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public String getCreatedBy() {
		return createdBy;
	}

	public void setCreatedBy(final String createdBy) {
		this.createdBy = createdBy;
	}

	public ReindexJob withCreatedBy(final String createdBy) {
		this.createdBy = createdBy;
		return this;
	}

	public OffsetDateTime getFinished() {
		return finished;
	}

	public void setFinished(final OffsetDateTime finished) {
		this.finished = finished;
	}

	public ReindexJob withFinished(final OffsetDateTime finished) {
		this.finished = finished;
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
		final var that = (ReindexJob) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(status, that.status)
			&& Objects.equals(created, that.created)
			&& Objects.equals(createdBy, that.createdBy)
			&& Objects.equals(finished, that.finished);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, status, created, createdBy, finished);
	}

	// Leaves out the caller, so that it is never logged
	@Override
	public String toString() {
		return "ReindexJob{"
			+ "id='" + id + '\''
			+ ", status='" + status + '\''
			+ ", created=" + created
			+ ", finished=" + finished
			+ '}';
	}
}
