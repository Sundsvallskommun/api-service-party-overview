package se.sundsvall.partyoverview.service.mapper;

import se.sundsvall.partyoverview.api.model.Note;
import se.sundsvall.partyoverview.integration.db.model.NoteEntity;

public final class NoteMapper {

	private NoteMapper() {}

	public static Note toNote(final NoteEntity note) {
		return Note.create()
			.withId(note.getId())
			.withNamespace(note.getNamespace())
			.withSubject(note.getSubject())
			.withBody(note.getBody())
			.withVersion(note.getVersion())
			.withCreated(note.getCreated())
			.withCreatedBy(note.getCreatedBy())
			.withModified(note.getModified())
			.withModifiedBy(note.getModifiedBy());
	}
}
