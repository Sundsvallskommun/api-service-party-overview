package se.sundsvall.partyoverview.service.mapper;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import se.sundsvall.partyoverview.api.model.Note;
import se.sundsvall.partyoverview.api.model.Participant;
import se.sundsvall.partyoverview.integration.db.model.NoteEntity;
import se.sundsvall.partyoverview.integration.db.model.ParticipantEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ParticipantType;

import static java.util.Comparator.comparing;

public final class NoteMapper {

	private static final Comparator<Participant> PARTICIPANT_ORDER = comparing(Participant::getType).thenComparing(Participant::getValue);

	private NoteMapper() {}

	/**
	 * @param  note the note, with its participants
	 * @return      the note, with its participants sorted by type and then value as the API gives them
	 */
	public static Note toNote(final NoteEntity note) {
		return Note.create()
			.withId(note.getId())
			.withNamespace(note.getNamespace())
			.withSubject(note.getSubject())
			.withBody(note.getBody())
			.withParticipants(toParticipants(note.getParticipants()))
			.withVersion(note.getVersion())
			.withCreated(note.getCreated())
			.withCreatedBy(note.getCreatedBy())
			.withModified(note.getModified())
			.withModifiedBy(note.getModifiedBy());
	}

	/**
	 * @param  participants the participants, validated, or null
	 * @return              the participants as they are stored: each value trimmed, a partyId in lower case and each
	 *                      participant once
	 */
	public static Set<ParticipantEmbeddable> toParticipantEmbeddables(final Collection<Participant> participants) {
		final var result = new LinkedHashSet<ParticipantEmbeddable>();
		Optional.ofNullable(participants).ifPresent(list -> list.forEach(participant -> {
			final var type = toParticipantType(participant.getType());
			final var value = participant.getValue().strip();
			result.add(ParticipantEmbeddable.create()
				.withType(type)
				.withValue(type == ParticipantType.PARTY_ID ? value.toLowerCase(Locale.ROOT) : value));
		}));
		return result;
	}

	private static List<Participant> toParticipants(final Collection<ParticipantEmbeddable> participants) {
		return participants.stream()
			.map(participant -> Participant.create().withType(toApiType(participant.getType())).withValue(participant.getValue()))
			.sorted(PARTICIPANT_ORDER)
			.toList();
	}

	private static ParticipantType toParticipantType(final String type) {
		return switch (type) {
			case "adAccount" -> ParticipantType.AD_ACCOUNT;
			case "partyId" -> ParticipantType.PARTY_ID;
			case "custom" -> ParticipantType.CUSTOM;
			default -> throw new IllegalArgumentException("Unknown participant type: " + type);
		};
	}

	private static String toApiType(final ParticipantType type) {
		return switch (type) {
			case AD_ACCOUNT -> "adAccount";
			case PARTY_ID -> "partyId";
			case CUSTOM -> "custom";
		};
	}
}
