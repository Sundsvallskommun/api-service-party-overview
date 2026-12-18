package se.sundsvall.partyoverview.scheduler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.partyoverview.service.search.SearchIndexRelay;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class SearchIndexRelaySchedulerTest {

	@Mock
	private SearchIndexRelay searchIndexRelayMock;

	@InjectMocks
	private SearchIndexRelayScheduler scheduler;

	@Test
	void relayRunsTheRelay() {
		scheduler.relay();

		verify(searchIndexRelayMock).run();
	}
}
