package se.sundsvall.partyoverview.service.mapper;

import se.sundsvall.partyoverview.api.model.HistoryEntry;
import se.sundsvall.partyoverview.api.model.PerformedBy;
import se.sundsvall.partyoverview.integration.db.model.AbstractHistoryEntity;

public final class HistoryMapper {

	private HistoryMapper() {}

	/**
	 * @param  entry an activity in the history of an engagement or a note
	 * @return       the activity
	 */
	public static HistoryEntry toHistoryEntry(final AbstractHistoryEntity<?> entry) {
		return HistoryEntry.create()
			.withType(entry.getType())
			.withDescription(entry.getDescription())
			.withPerformedBy(entry.getPerformedByType() == null && entry.getPerformedBy() == null
				? null
				: PerformedBy.create()
					.withType(entry.getPerformedByType())
					.withValue(entry.getPerformedBy()))
			.withOccurred(entry.getOccurred());
	}
}
