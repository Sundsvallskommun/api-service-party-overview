package se.sundsvall.partyoverview.integration.db.search;

import java.io.IOException;
import org.apache.http.entity.StringEntity;
import org.elasticsearch.client.Request;
import org.elasticsearch.client.Response;
import org.elasticsearch.client.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.boot.health.contributor.Status;
import se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OpenSearchHealthIndicatorTest {

	@Mock
	private OpenSearchClient openSearchClient;

	@Mock
	private RestClient restClient;

	@Mock
	private Response response;

	@Mock
	private SearchIndexQueueRepository queueRepository;

	private OpenSearchHealthIndicator indicator;

	@BeforeEach
	void setup() throws IOException {
		indicator = new OpenSearchHealthIndicator(openSearchClient, queueRepository);
		when(openSearchClient.restClient()).thenReturn(restClient);
		when(restClient.performRequest(any())).thenReturn(response);
		when(openSearchClient.indexExists()).thenReturn(true);
	}

	@Test
	void upWhenTheClusterIsGreenAndTheIndexIsThere() throws IOException {
		clusterStatus("green");

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(Status.UP);
		assertThat(health.getDetails()).containsEntry("clusterName", "party-overview").containsEntry("clusterStatus", "green").hasSize(2);
		final var request = ArgumentCaptor.forClass(Request.class);
		verify(restClient).performRequest(request.capture());
		assertThat(request.getValue().getEndpoint()).isEqualTo("/_cluster/health");
	}

	@Test
	void upWhenTheClusterIsYellow() throws IOException {
		clusterStatus("yellow");

		assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);
	}

	@Test
	void downWhenTheClusterIsRed() throws IOException {
		clusterStatus("red");

		assertThat(indicator.health().getStatus()).isEqualTo(Status.DOWN);
	}

	@Test
	void downWhenTheIndexIsMissing() throws IOException {
		clusterStatus("green");
		when(openSearchClient.indexExists()).thenReturn(false);

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(Status.DOWN);
		assertThat(health.getDetails()).containsEntry("index", OpenSearchHealthIndicator.INDEX_MISSING);
	}

	@Test
	void downWithoutTheMessageWhenOpenSearchDoesNotAnswer() throws IOException {
		when(restClient.performRequest(any())).thenThrow(new IOException("Connection refused: secret details"));

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(Status.DOWN);
		assertThat(health.getDetails()).containsExactlyEntriesOf(java.util.Map.of("error", "IOException"));
	}

	@Test
	void downWhenACustomerHasFailedTooManyTimes() throws IOException {
		clusterStatus("green");
		when(queueRepository.existsByAttemptsGreaterThanEqual(SearchIndexQueueRepository.MAX_ATTEMPTS)).thenReturn(true);

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(Status.DOWN);
		assertThat(health.getDetails()).containsEntry("queue", OpenSearchHealthIndicator.FAILED_CUSTOMERS);
	}

	private void clusterStatus(final String status) throws IOException {
		when(response.getEntity()).thenReturn(new StringEntity("""
			{"cluster_name": "party-overview", "status": "%s"}""".formatted(status)));
	}
}
