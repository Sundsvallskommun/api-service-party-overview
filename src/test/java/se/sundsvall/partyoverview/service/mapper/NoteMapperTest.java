package se.sundsvall.partyoverview.service.mapper;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import se.sundsvall.partyoverview.api.model.Note;
import se.sundsvall.partyoverview.integration.db.model.NoteEntity;

import static org.assertj.core.api.Assertions.assertThat;

class NoteMapperTest {

	private static final OffsetDateTime CREATED = OffsetDateTime.parse("2026-11-02T10:15:30+01:00");

	@Test
	void toNote() {
		final var entity = NoteEntity.create()
			.withId("note-id")
			.withNamespace("CONTACTCENTER")
			.withSubject("Samtal")
			.withBody("Kunden ringde.")
			.withVersion(3)
			.withCreated(CREATED)
			.withCreatedBy("joe01doe")
			.withModified(CREATED.plusDays(1))
			.withModifiedBy("ann02doe");

		assertThat(NoteMapper.toNote(entity)).isEqualTo(Note.create()
			.withId("note-id")
			.withNamespace("CONTACTCENTER")
			.withSubject("Samtal")
			.withBody("Kunden ringde.")
			.withVersion(3L)
			.withCreated(CREATED)
			.withCreatedBy("joe01doe")
			.withModified(CREATED.plusDays(1))
			.withModifiedBy("ann02doe"));
	}
}
