package se.sundsvall.partyoverview.api.model;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static com.google.code.beanmatchers.BeanMatchers.registerValueGenerator;
import static java.time.ZoneId.systemDefault;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class NoteTest {

	private static final OffsetDateTime CREATED = OffsetDateTime.parse("2026-11-02T10:15:30+01:00");
	private static final Random RANDOM = new Random();

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> OffsetDateTime.now(systemDefault()).plusDays(RANDOM.nextInt(1000)), OffsetDateTime.class);
	}

	@Test
	void testBean() {
		assertThat(Note.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals()));
	}

	@Test
	void testBuilderMethods() {
		final var participants = List.of(Participant.create().withType("adAccount").withValue("joe01doe"));

		final var note = note(participants);

		assertThat(note).hasNoNullFieldsOrProperties();
		assertThat(note.getId()).isEqualTo("3c1d6a0e-5b8f-4f0a-9d2e-6f7a8b9c0d1e");
		assertThat(note.getNamespace()).isEqualTo("CONTACTCENTER");
		assertThat(note.getSubject()).isEqualTo("Samtal");
		assertThat(note.getBody()).isEqualTo("Kunden ringde.");
		assertThat(note.getParticipants()).isEqualTo(participants);
		assertThat(note.getVersion()).isEqualTo(3L);
		assertThat(note.getCreated()).isEqualTo(CREATED);
		assertThat(note.getCreatedBy()).isEqualTo("joe01doe");
		assertThat(note.getModified()).isEqualTo(CREATED.plusDays(1));
		assertThat(note.getModifiedBy()).isEqualTo("ann02doe");
	}

	@Test
	void toStringLeavesTheTextsParticipantsAndCallersOut() {
		assertThat(note(List.of(Participant.create().withType("adAccount").withValue("bob03doe"))).toString())
			.contains("3c1d6a0e-5b8f-4f0a-9d2e-6f7a8b9c0d1e", "CONTACTCENTER", "version=3")
			.doesNotContain("Samtal", "Kunden ringde.", "bob03doe", "joe01doe", "ann02doe");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(Note.create()).hasAllNullFieldsOrProperties();
		assertThat(new Note()).hasAllNullFieldsOrProperties();
	}

	private static Note note(final List<Participant> participants) {
		return Note.create()
			.withId("3c1d6a0e-5b8f-4f0a-9d2e-6f7a8b9c0d1e")
			.withNamespace("CONTACTCENTER")
			.withSubject("Samtal")
			.withBody("Kunden ringde.")
			.withParticipants(participants)
			.withVersion(3L)
			.withCreated(CREATED)
			.withCreatedBy("joe01doe")
			.withModified(CREATED.plusDays(1))
			.withModifiedBy("ann02doe");
	}
}
