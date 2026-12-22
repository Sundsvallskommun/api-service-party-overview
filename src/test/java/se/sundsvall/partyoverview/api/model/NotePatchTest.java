package se.sundsvall.partyoverview.api.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NotePatchTest {

	@Test
	void holdsTheMembers() {
		final var patch = new NotePatch("Samtal om bygglov", "Kunden ringde.");

		assertThat(patch.subject()).isEqualTo("Samtal om bygglov");
		assertThat(patch.body()).isEqualTo("Kunden ringde.");
	}
}
