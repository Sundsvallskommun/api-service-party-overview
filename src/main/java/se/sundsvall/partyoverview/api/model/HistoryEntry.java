package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.util.Objects;

@Schema(description = "An activity in the history")
public class HistoryEntry {

	@Schema(description = "The type of activity", examples = "STATUS_CHANGED")
	private String type;

	@Schema(description = "The description of the activity", examples = "Ärendet har avslutats")
	private String description;

	@Schema(description = "Who performed the activity")
	private PerformedBy performedBy;

	@Schema(description = "When the activity occurred", examples = "2026-11-03T08:00:00+01:00")
	private OffsetDateTime occurred;

	public static HistoryEntry create() {
		return new HistoryEntry();
	}

	public String getType() {
		return type;
	}

	public void setType(final String type) {
		this.type = type;
	}

	public HistoryEntry withType(final String type) {
		this.type = type;
		return this;
	}

	public String getDescription() {
		return description;
	}

	public void setDescription(final String description) {
		this.description = description;
	}

	public HistoryEntry withDescription(final String description) {
		this.description = description;
		return this;
	}

	public PerformedBy getPerformedBy() {
		return performedBy;
	}

	public void setPerformedBy(final PerformedBy performedBy) {
		this.performedBy = performedBy;
	}

	public HistoryEntry withPerformedBy(final PerformedBy performedBy) {
		this.performedBy = performedBy;
		return this;
	}

	public OffsetDateTime getOccurred() {
		return occurred;
	}

	public void setOccurred(final OffsetDateTime occurred) {
		this.occurred = occurred;
	}

	public HistoryEntry withOccurred(final OffsetDateTime occurred) {
		this.occurred = occurred;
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
		final var that = (HistoryEntry) o;
		return Objects.equals(type, that.type)
			&& Objects.equals(description, that.description)
			&& Objects.equals(performedBy, that.performedBy)
			&& Objects.equals(occurred, that.occurred);
	}

	@Override
	public int hashCode() {
		return Objects.hash(type, description, performedBy, occurred);
	}

	@Override
	public String toString() {
		return "HistoryEntry{"
			+ "type='" + type + '\''
			+ ", description='" + description + '\''
			+ ", performedBy=" + performedBy
			+ ", occurred=" + occurred
			+ '}';
	}
}
