package se.sundsvall.partyoverview.service.protection;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.PersonToCheck;
import se.sundsvall.partyoverview.integration.exception.AccessRefusedProblem;
import se.sundsvall.partyoverview.integration.exception.BadRequestProblem;
import se.sundsvall.partyoverview.service.party.PartyLookup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atMost;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith({
	MockitoExtension.class, OutputCaptureExtension.class
})
class RefreshLookupTest {

	private static final BadRequestProblem BAD_REQUEST = new BadRequestProblem("citizen answered 400 Bad Request");

	private final RefreshRun run = new RefreshRun(100);

	@Mock
	private PartyLookup partyLookupMock;

	@InjectMocks
	private RefreshLookup refreshLookup;

	@Test
	void onePersonOf100ThatGives400CostsAtMost14ExtraCalls() {
		final var persons = persons(100);
		final var bad = persons.get(37).getPartyId();
		answer400For(Set.of(bad));

		final var answers = refreshLookup.lookUpPersons(persons, new UnansweredLookups(), run);

		assertThat(answers).extracting(PersonAnswer::partyId).containsExactlyElementsOf(partyIds(persons).stream().filter(partyId -> !partyId.equals(bad)).toList());
		assertThat(run.summary()).isEqualTo("Failures in the nightly check: 1. What failed is tried again in the next run. Failed partyIds: " + bad);
		verify(partyLookupMock, atMost(15)).citizens(anyString(), anyCollection(), any());
	}

	/**
	 * Every call gives 400, so the 100 splits are used in the first two batches. Each split makes two calls, and each
	 * batch one, and no later batch is split.
	 */
	@Test
	void theSplitsOfARunAreLimited(final CapturedOutput output) {
		final var batches = List.of(persons(100), persons(100), persons(100));
		answer400For(Set.copyOf(batches.stream().flatMap(batch -> partyIds(batch).stream()).toList()));

		batches.forEach(batch -> assertThat(refreshLookup.lookUpPersons(batch, new UnansweredLookups(), run)).isEmpty());

		verify(partyLookupMock, times(203)).citizens(anyString(), anyCollection(), any());
		assertThat(run.summary())
			.contains(partyIds(batches.getFirst()).subList(0, 10))
			.doesNotContain(partyIds(batches.getFirst()).get(10))
			.endsWith(" and 90 more");
		assertThat(output).contains("A batch in the nightly check's pass over persons failed (citizen answered 400 Bad Request)");
	}

	@Test
	void deniedAccessInASplitCallIsThrown() {
		final var persons = persons(2);
		when(partyLookupMock.citizens(anyString(), argThat(partyIds -> partyIds != null && partyIds.size() == 2), any())).thenThrow(BAD_REQUEST);
		when(partyLookupMock.citizens(anyString(), argThat(partyIds -> partyIds != null && partyIds.size() == 1), any())).thenThrow(new AccessRefusedProblem("citizen answered 401 Unauthorized"));
		final var unanswered = new UnansweredLookups();

		assertThatThrownBy(() -> refreshLookup.lookUpPersons(persons, unanswered, run)).isInstanceOf(AccessRefusedProblem.class);
		assertThat(run.failures()).isZero();
	}

	private void answer400For(final Set<String> bad) {
		when(partyLookupMock.citizens(anyString(), anyCollection(), any())).thenAnswer(invocation -> {
			final Collection<String> partyIds = invocation.getArgument(1);
			if (partyIds.stream().anyMatch(bad::contains)) {
				throw BAD_REQUEST;
			}
			return Optional.of(Map.of());
		});
	}

	private static List<String> partyIds(final List<PersonToCheck> persons) {
		return persons.stream().map(PersonToCheck::getPartyId).toList();
	}

	private static List<PersonToCheck> persons(final int count) {
		return IntStream.range(0, count).<PersonToCheck>mapToObj(_ -> new Person(UUID.randomUUID().toString(), UUID.randomUUID().toString(), "2281")).toList();
	}

	private record Person(String getId, String getPartyId, String getMunicipalityId)
		implements
		PersonToCheck {
	}
}
