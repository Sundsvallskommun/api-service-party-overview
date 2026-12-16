package se.sundsvall.partyoverview.api.model;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NotePatchTest {

	@Test
	void holdsTheMembers() {
		final var participants = List.of(Participant.create().withType("custom").withValue("Bo"));

		final var patch = new NotePatch("Samtal om bygglov", "Kunden ringde.", participants);

		assertThat(patch.subject()).isEqualTo("Samtal om bygglov");
		assertThat(patch.body()).isEqualTo("Kunden ringde.");
		assertThat(patch.participants()).isEqualTo(participants);
	}
}
