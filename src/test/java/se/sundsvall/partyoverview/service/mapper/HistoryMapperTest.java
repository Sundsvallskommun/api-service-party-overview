package se.sundsvall.partyoverview.service.mapper;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import se.sundsvall.partyoverview.api.model.HistoryEntry;
import se.sundsvall.partyoverview.api.model.PerformedBy;
import se.sundsvall.partyoverview.integration.db.model.EngagementHistoryEntity;
import se.sundsvall.partyoverview.integration.db.model.NoteHistoryEntity;

import static java.time.ZoneId.systemDefault;
import static org.assertj.core.api.Assertions.assertThat;

class HistoryMapperTest {

	@Test
	void toHistoryEntry() {
		final var occurred = OffsetDateTime.now(systemDefault());
		final var entry = EngagementHistoryEntity.create()
			.withType("STATUS_CHANGED")
			.withDescription("Ärendet har avslutats")
			.withPerformedByType("adAccount")
			.withPerformedBy("joe01doe")
			.withOccurred(occurred);

		assertThat(HistoryMapper.toHistoryEntry(entry)).isEqualTo(HistoryEntry.create()
			.withType("STATUS_CHANGED")
			.withDescription("Ärendet har avslutats")
			.withPerformedBy(PerformedBy.create().withType("adAccount").withValue("joe01doe"))
			.withOccurred(occurred));
	}

	@Test
	void toHistoryEntryWithoutPerformer() {
		assertThat(HistoryMapper.toHistoryEntry(EngagementHistoryEntity.create().withType("CREATED")).getPerformedBy()).isNull();
		assertThat(HistoryMapper.toHistoryEntry(EngagementHistoryEntity.create().withPerformedBy("joe01doe")).getPerformedBy())
			.isEqualTo(PerformedBy.create().withValue("joe01doe"));
		assertThat(HistoryMapper.toHistoryEntry(EngagementHistoryEntity.create().withPerformedByType("adAccount")).getPerformedBy())
			.isEqualTo(PerformedBy.create().withType("adAccount"));
	}

	@Test
	void toHistoryEntryOfANote() {
		final var occurred = OffsetDateTime.now(systemDefault());

		assertThat(HistoryMapper.toHistoryEntry(NoteHistoryEntity.create()
			.withType("UPDATED")
			.withPerformedByType("AD_ACCOUNT")
			.withPerformedBy("joe01doe")
			.withOccurred(occurred))).isEqualTo(HistoryEntry.create()
				.withType("UPDATED")
				.withPerformedBy(PerformedBy.create().withType("AD_ACCOUNT").withValue("joe01doe"))
				.withOccurred(occurred));
	}
}
