package se.sundsvall.partyoverview.scheduler;

import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.dept44.scheduling.health.Dept44HealthUtility;
import se.sundsvall.partyoverview.service.search.SearchIndexRelay;

import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SearchIndexRelaySchedulerTest {

	@Mock
	private SearchIndexRelay searchIndexRelayMock;

	@Mock
	private Dept44HealthUtility dept44HealthUtilityMock;

	@InjectMocks
	private SearchIndexRelayScheduler scheduler;

	@Test
	void relayRunsTheRelay() {
		when(searchIndexRelayMock.run()).thenReturn(Optional.empty());

		scheduler.relay();

		verify(searchIndexRelayMock).run();
		verifyNoInteractions(dept44HealthUtilityMock);
	}

	@Test
	void anOutageMakesTheJobUnhealthyFromTheThirdRunInARow() {
		when(searchIndexRelayMock.run()).thenReturn(Optional.of("OpenSearch is full"));

		scheduler.relay();
		scheduler.relay();
		verifyNoInteractions(dept44HealthUtilityMock);

		scheduler.relay();
		scheduler.relay();
		verify(dept44HealthUtilityMock, times(2)).setHealthIndicatorUnhealthy("search-index-relay", "The relay stopped, and the queue is left as it is: OpenSearch is full");
	}

	@Test
	void aRunThatDoesNotStopStartsTheCountAnew() {
		final var stopped = Optional.of("OpenSearch is full");
		when(searchIndexRelayMock.run()).thenReturn(stopped, stopped, Optional.empty(), stopped, stopped);

		IntStream.range(0, 5).forEach(_ -> scheduler.relay());

		verifyNoInteractions(dept44HealthUtilityMock);
	}
}
