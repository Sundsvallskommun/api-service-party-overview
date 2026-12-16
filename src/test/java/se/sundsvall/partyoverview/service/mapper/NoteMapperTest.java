package se.sundsvall.partyoverview.service.mapper;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import se.sundsvall.partyoverview.api.model.Note;
import se.sundsvall.partyoverview.api.model.Participant;
import se.sundsvall.partyoverview.integration.db.model.NoteEntity;
import se.sundsvall.partyoverview.integration.db.model.ParticipantEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ParticipantType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NoteMapperTest {

	private static final String PARTY_ID = "81471222-5798-11e9-ae24-57fa13b361e1";
	private static final OffsetDateTime CREATED = OffsetDateTime.parse("2026-11-02T10:15:30+01:00");

	@Test
	void toNote() {
		final var entity = NoteEntity.create()
			.withId("note-id")
			.withNamespace("CONTACTCENTER")
			.withSubject("Samtal")
			.withBody("Kunden ringde.")
			.withParticipants(Set.of(
				participant(ParticipantType.PARTY_ID, PARTY_ID),
				participant(ParticipantType.CUSTOM, "b"),
				participant(ParticipantType.AD_ACCOUNT, "joe01doe"),
				participant(ParticipantType.CUSTOM, "B"),
				participant(ParticipantType.CUSTOM, "a")))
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
			.withParticipants(List.of(
				Participant.create().withType("adAccount").withValue("joe01doe"),
				Participant.create().withType("custom").withValue("B"),
				Participant.create().withType("custom").withValue("a"),
				Participant.create().withType("custom").withValue("b"),
				Participant.create().withType("partyId").withValue(PARTY_ID)))
			.withVersion(3L)
			.withCreated(CREATED)
			.withCreatedBy("joe01doe")
			.withModified(CREATED.plusDays(1))
			.withModifiedBy("ann02doe"));
	}

	@Test
	void toNoteWithoutParticipants() {
		assertThat(NoteMapper.toNote(NoteEntity.create().withBody("b")).getParticipants()).isEmpty();
	}

	@Test
	void toParticipantEmbeddablesTrimsLowersPartyIdsAndKeepsEachOnce() {
		final var participants = new ArrayList<Participant>();
		participants.add(Participant.create().withType("adAccount").withValue(" Joe01Doe "));
		participants.add(Participant.create().withType("adAccount").withValue("Joe01Doe"));
		participants.add(Participant.create().withType("adAccount").withValue("joe01doe"));
		participants.add(Participant.create().withType("partyId").withValue(" " + PARTY_ID.toUpperCase() + " "));
		participants.add(Participant.create().withType("partyId").withValue(PARTY_ID));
		participants.add(Participant.create().withType("custom").withValue("Anna Berg"));

		assertThat(NoteMapper.toParticipantEmbeddables(participants)).containsExactlyInAnyOrder(
			participant(ParticipantType.AD_ACCOUNT, "Joe01Doe"),
			participant(ParticipantType.AD_ACCOUNT, "joe01doe"),
			participant(ParticipantType.PARTY_ID, PARTY_ID),
			participant(ParticipantType.CUSTOM, "Anna Berg"));
	}

	@Test
	void toParticipantEmbeddablesWithoutParticipants() {
		assertThat(NoteMapper.toParticipantEmbeddables(null)).isEmpty();
		assertThat(NoteMapper.toParticipantEmbeddables(List.of())).isEmpty();
	}

	@Test
	void toParticipantEmbeddablesRejectsATypeThatValidationLetThrough() {
		final var participants = List.of(Participant.create().withType("email").withValue("a@b.se"));

		assertThatThrownBy(() -> NoteMapper.toParticipantEmbeddables(participants)).isInstanceOf(IllegalArgumentException.class);
	}

	private static ParticipantEmbeddable participant(final ParticipantType type, final String value) {
		return ParticipantEmbeddable.create().withType(type).withValue(value);
	}
}
