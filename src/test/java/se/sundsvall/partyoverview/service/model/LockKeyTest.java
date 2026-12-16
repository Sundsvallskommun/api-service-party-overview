package se.sundsvall.partyoverview.service.model;

import java.util.TreeSet;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LockKeyTest {

	@Test
	void sortsByPartyIdAndThenMunicipality() {
		final var keys = new TreeSet<LockKey>();
		keys.add(new LockKey("2281", "b"));
		keys.add(new LockKey("2262", "b"));
		keys.add(new LockKey("2281", "a"));
		keys.add(new LockKey("2262", "b"));

		assertThat(keys).containsExactly(new LockKey("2281", "a"), new LockKey("2262", "b"), new LockKey("2281", "b"));
	}
}
