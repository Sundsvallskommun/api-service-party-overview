package se.sundsvall.partyoverview.integration.db.search;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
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
import org.springframework.dao.InvalidDataAccessResourceUsageException;
import se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository;
import se.sundsvall.partyoverview.integration.db.SearchReindexJobRepository;
import se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus;
import se.sundsvall.partyoverview.integration.db.model.SearchReindexJobEntity;

import static java.time.ZoneOffset.UTC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.COMPLETED;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.FAILED;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.INTERRUPTED;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.RUNNING;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OpenSearchHealthIndicatorTest {

	private static final Status RESTRICTED = new Status("RESTRICTED");
	private static final Instant NOW = Instant.parse("2026-12-21T10:00:00Z");
	private static final OffsetDateTime NOW_UTC = NOW.atOffset(UTC);
	private static final Duration UNHEALTHY_AFTER = Duration.ofHours(1);
	private static final Duration LOCK_AT_MOST_FOR = Duration.ofMinutes(5);

	@Mock
	private OpenSearchClient openSearchClient;

	@Mock
	private RestClient restClient;

	@Mock
	private Response response;

	@Mock
	private SearchIndexQueueRepository queueRepository;

	@Mock
	private SearchReindexJobRepository jobRepository;

	private SearchMappingState mappingState;

	private OpenSearchHealthIndicator indicator;

	@BeforeEach
	void setup() throws IOException {
		mappingState = new SearchMappingState(Clock.fixed(NOW, UTC));
		indicator = new OpenSearchHealthIndicator(openSearchClient, queueRepository, jobRepository, mappingState, UNHEALTHY_AFTER, LOCK_AT_MOST_FOR, Clock.fixed(NOW, UTC));
		when(openSearchClient.restClient()).thenReturn(restClient);
		when(restClient.performRequest(any())).thenReturn(response);
		when(openSearchClient.indexExists()).thenReturn(true);
	}

	@Test
	void upWhenTheClusterIsGreenAndTheIndexIsThere() throws IOException {
		clusterStatus("green");
		latestJob(COMPLETED, NOW_UTC.minusDays(1));

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(Status.UP);
		assertThat(health.getDetails()).containsEntry("clusterName", "party-overview").containsEntry("clusterStatus", "green").hasSize(2);
		final var request = ArgumentCaptor.forClass(Request.class);
		verify(restClient).performRequest(request.capture());
		assertThat(request.getValue().getEndpoint()).isEqualTo("/_cluster/health");
		verify(queueRepository).existsPendingCreatedBefore(NOW_UTC.minus(UNHEALTHY_AFTER));
	}

	@Test
	void upWhenTheClusterIsYellow() throws IOException {
		clusterStatus("yellow");

		assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);
	}

	@Test
	void restrictedWhenTheClusterIsRed() throws IOException {
		clusterStatus("red");

		assertThat(indicator.health().getStatus()).isEqualTo(RESTRICTED);
	}

	@Test
	void restrictedWhenTheIndexIsMissing() throws IOException {
		clusterStatus("green");
		when(openSearchClient.indexExists()).thenReturn(false);

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(RESTRICTED);
		assertThat(health.getDetails()).containsEntry("index", OpenSearchHealthIndicator.INDEX_MISSING);
	}

	@Test
	void restrictedWithoutTheMessageWhenOpenSearchDoesNotAnswer() throws IOException {
		when(restClient.performRequest(any())).thenThrow(new IOException("Connection refused: secret details"));

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(RESTRICTED);
		assertThat(health.getDetails()).containsExactlyEntriesOf(Map.of("error", "IOException"));
	}

	@Test
	void restrictedWhenACustomerHasFailedTooManyTimes() throws IOException {
		clusterStatus("green");
		when(queueRepository.existsByAttemptsGreaterThanEqual(SearchIndexQueueRepository.MAX_ATTEMPTS)).thenReturn(true);

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(RESTRICTED);
		assertThat(health.getDetails()).containsEntry("queue", OpenSearchHealthIndicator.FAILED_CUSTOMERS);
	}

	@Test
	void restrictedWhenACustomerHasWaitedTooLong() throws IOException {
		clusterStatus("green");
		when(queueRepository.existsPendingCreatedBefore(NOW_UTC.minus(UNHEALTHY_AFTER))).thenReturn(true);

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(RESTRICTED);
		assertThat(health.getDetails()).containsEntry("relay", OpenSearchHealthIndicator.WAITING_CUSTOMERS);
	}

	@Test
	void theWaitDuringARunningReindexingIsAllowed() throws IOException {
		clusterStatus("green");
		latestJob(RUNNING, NOW_UTC.minusMinutes(1));
		when(queueRepository.existsPendingCreatedBefore(any())).thenReturn(true);

		assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);
		verify(queueRepository, never()).existsPendingCreatedBefore(any());
	}

	@Test
	void theWaitIsCountedFromTheEndOfTheLatestReindexing() throws IOException {
		clusterStatus("green");
		when(queueRepository.existsPendingCreatedBefore(any())).thenReturn(true);

		when(jobRepository.findFirstByOrderByCreatedDescIdDesc())
			.thenReturn(Optional.of(SearchReindexJobEntity.create().withStatus(COMPLETED).withHeartbeat(NOW_UTC.minusHours(3)).withFinished(NOW_UTC.minusMinutes(59))));
		assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);

		when(jobRepository.findFirstByOrderByCreatedDescIdDesc())
			.thenReturn(Optional.of(SearchReindexJobEntity.create().withStatus(COMPLETED).withHeartbeat(NOW_UTC.minusHours(3)).withFinished(NOW_UTC.minusMinutes(61))));
		assertThat(indicator.health().getDetails()).containsEntry("relay", OpenSearchHealthIndicator.WAITING_CUSTOMERS);
		verify(queueRepository).existsPendingCreatedBefore(NOW_UTC.minus(UNHEALTHY_AFTER));
	}

	@Test
	void restrictedWhenTheLatestReindexingFailed() throws IOException {
		clusterStatus("green");
		latestJob(FAILED, NOW_UTC.minusMinutes(1));

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(RESTRICTED);
		assertThat(health.getDetails()).containsEntry("reindexing", OpenSearchHealthIndicator.UNFINISHED_REINDEXING);
	}

	@Test
	void restrictedWhenTheLatestReindexingWasInterrupted() throws IOException {
		clusterStatus("green");
		latestJob(RUNNING, NOW_UTC.minus(UNHEALTHY_AFTER).minusSeconds(1));

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(RESTRICTED);
		assertThat(health.getDetails()).containsEntry("reindexing", OpenSearchHealthIndicator.UNFINISHED_REINDEXING);
		verify(queueRepository).existsPendingCreatedBefore(NOW_UTC.minus(UNHEALTHY_AFTER));
	}

	@Test
	void restrictedWhenTheLatestReindexingWasSavedAsInterrupted() throws IOException {
		clusterStatus("green");
		latestJob(INTERRUPTED, NOW_UTC.minusHours(1));

		assertThat(indicator.health().getDetails()).containsEntry("reindexing", OpenSearchHealthIndicator.UNFINISHED_REINDEXING);
	}

	@Test
	void restrictedWhenTheMappingCouldNotBeUpdatedAndNoReindexingHasRun() throws IOException {
		clusterStatus("green");
		mappingState.updateFailed();

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(RESTRICTED);
		assertThat(health.getDetails()).containsEntry("mapping", OpenSearchHealthIndicator.OUTDATED_MAPPING);
	}

	@Test
	void theMappingIsRestrictedUntilAReindexingThatStartedLaterCompletes() throws IOException {
		clusterStatus("green");
		mappingState.updateFailed();

		latestJob(COMPLETED, NOW_UTC, NOW_UTC);
		assertThat(indicator.health().getStatus()).isEqualTo(RESTRICTED);

		latestJob(RUNNING, NOW_UTC, NOW_UTC.plusSeconds(1));
		assertThat(indicator.health().getStatus()).isEqualTo(RESTRICTED);

		latestJob(COMPLETED, NOW_UTC, NOW_UTC.plusSeconds(1));
		assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);
	}

	@Test
	void downWhenTheQueueCannotBeRead() throws IOException {
		clusterStatus("green");
		when(queueRepository.existsByAttemptsGreaterThanEqual(SearchIndexQueueRepository.MAX_ATTEMPTS))
			.thenThrow(new InvalidDataAccessResourceUsageException("Table 'search_index_queue' doesn't exist"));

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(Status.DOWN);
		assertThat(health.getDetails()).containsKey("error");
	}

	private void clusterStatus(final String status) throws IOException {
		when(response.getEntity()).thenReturn(new StringEntity("""
			{"cluster_name": "party-overview", "status": "%s"}""".formatted(status)));
	}

	private void latestJob(final ReindexJobStatus status, final OffsetDateTime heartbeat) {
		latestJob(status, heartbeat, heartbeat);
	}

	private void latestJob(final ReindexJobStatus status, final OffsetDateTime heartbeat, final OffsetDateTime created) {
		when(jobRepository.findFirstByOrderByCreatedDescIdDesc())
			.thenReturn(Optional.of(SearchReindexJobEntity.create().withStatus(status).withHeartbeat(heartbeat).withCreated(created)));
	}
}
