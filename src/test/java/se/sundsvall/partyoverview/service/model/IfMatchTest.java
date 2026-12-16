package se.sundsvall.partyoverview.service.model;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IfMatchTest {

	@Test
	void matchesWhenOneTagIsTheVersion() {
		final var ifMatch = new IfMatch(Set.of("2", "3"));

		assertThat(ifMatch.matches(3)).isTrue();
		assertThat(ifMatch.matches(4)).isFalse();
		assertThat(new IfMatch(Set.of("03")).matches(3)).isFalse();
		assertThat(new IfMatch(Set.of()).matches(0)).isFalse();
	}

	@Test
	void keepsACopyOfTheTags() {
		final var tags = new HashSet<>(Set.of("3"));
		final var ifMatch = new IfMatch(tags);

		tags.add("4");

		assertThat(ifMatch.tags()).containsExactly("3");
	}
}
