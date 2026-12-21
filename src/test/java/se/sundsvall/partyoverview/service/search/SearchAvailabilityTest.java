package se.sundsvall.partyoverview.service.search;

import org.junit.jupiter.api.Test;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;

class SearchAvailabilityTest {

	@Test
	void anEnabledSearchCanBeUsed() {
		final var availability = new SearchAvailability(true);

		assertThat(availability.isEnabled()).isTrue();
		assertThatNoException().isThrownBy(availability::verifyEnabled);
	}

	@Test
	void aDisabledSearchGives503() {
		final var availability = new SearchAvailability(false);

		assertThat(availability.isEnabled()).isFalse();
		assertThatThrownBy(availability::verifyEnabled)
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(SERVICE_UNAVAILABLE);
				assertThat(problem.getDetail()).isEqualTo(SearchAvailability.SEARCH_DISABLED);
			});
	}
}
