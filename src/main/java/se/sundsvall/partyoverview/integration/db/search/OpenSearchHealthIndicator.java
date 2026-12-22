package se.sundsvall.partyoverview.integration.db.search;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Set;
import org.elasticsearch.client.Request;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.health.contributor.AbstractHealthIndicator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository;
import se.sundsvall.partyoverview.integration.db.SearchReindexJobRepository;
import se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus;
import se.sundsvall.partyoverview.integration.db.model.SearchReindexJobEntity;
import tools.jackson.databind.json.JsonMapper;

import static se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository.MAX_ATTEMPTS;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.COMPLETED;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.FAILED;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.INTERRUPTED;

/**
 * The health of the search index (§6.2). It is RESTRICTED when OpenSearch does not answer or is red, when the index is
 * missing, when a customer in {@code search_index_queue} has failed {@value SearchIndexQueueRepository#MAX_ATTEMPTS}
 * times, when a row that the relay is to write has waited longer than {@code search.relay.unhealthy-after}, counted
 * from the end of a reindexing that held the relay meanwhile, when the latest reindexing failed or was interrupted, and
 * when this pod could not update the index's mapping after its start and no reindexing started later has completed.
 * It is DOWN when the queue or the jobs cannot be read. Only there when the search is turned on.
 * <p>
 * It is part of the overall health, which Spring Boot Admin alerts on, but not of the readiness: the rest of the
 * service works without the search, and taking the pod out of rotation would not bring OpenSearch back.
 */
@Component("openSearch")
@ConditionalOnProperty(name = "spring.jpa.properties.hibernate.search.enabled", havingValue = "true")
public class OpenSearchHealthIndicator extends AbstractHealthIndicator {

	private static final Status RESTRICTED = new Status("RESTRICTED");
	private static final String CLUSTER_NAME = "clusterName";
	private static final String CLUSTER_STATUS = "clusterStatus";
	private static final String ERROR = "error";
	private static final String INDEX = "index";
	static final String INDEX_MISSING = "The index is missing, and a reindexing creates it";
	private static final String QUEUE = "queue";
	static final String FAILED_CUSTOMERS = "A customer could not be indexed in " + MAX_ATTEMPTS + " attempts, and stays in search_index_queue until it is marked again or the index is rebuilt";
	private static final String RELAY = "relay";
	static final String WAITING_CUSTOMERS = "A customer has waited in search_index_queue for longer than search.relay.unhealthy-after";
	private static final String REINDEXING = "reindexing";
	static final String UNFINISHED_REINDEXING = "The latest reindexing failed or was interrupted, and the index may be incomplete until a reindexing completes";

	private static final String MAPPING = "mapping";
	static final String OUTDATED_MAPPING = "The mapping of the index could not be updated when the service started. A reindexing creates the index anew";

	private static final Set<ReindexJobStatus> UNFINISHED = Set.of(FAILED, INTERRUPTED);

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private final OpenSearchClient openSearchClient;
	private final SearchIndexQueueRepository searchIndexQueueRepository;
	private final SearchReindexJobRepository searchReindexJobRepository;
	private final SearchMappingState searchMappingState;
	private final Duration unhealthyAfter;
	private final Duration lockAtMostFor;
	private final Clock clock;

	// Bound by their keys rather than through SearchProperties, so that integration does not depend on service. The
	// values are validated there.
	public OpenSearchHealthIndicator(final OpenSearchClient openSearchClient, final SearchIndexQueueRepository searchIndexQueueRepository,
		final SearchReindexJobRepository searchReindexJobRepository, final SearchMappingState searchMappingState, @Value("${search.relay.unhealthy-after}") final Duration unhealthyAfter,
		@Value("${search.reindex.lock-at-most-for}") final Duration lockAtMostFor, final Clock clock) {
		super("The search index queue or the reindexing jobs could not be read");
		this.openSearchClient = openSearchClient;
		this.searchIndexQueueRepository = searchIndexQueueRepository;
		this.searchReindexJobRepository = searchReindexJobRepository;
		this.searchMappingState = searchMappingState;
		this.unhealthyAfter = unhealthyAfter;
		this.lockAtMostFor = lockAtMostFor;
		this.clock = clock;
	}

	@Override
	protected void doHealthCheck(final Health.Builder builder) {
		builder.up();
		checkOpenSearch(builder);
		if (searchIndexQueueRepository.existsByAttemptsGreaterThanEqual(MAX_ATTEMPTS)) {
			builder.status(RESTRICTED).withDetail(QUEUE, FAILED_CUSTOMERS);
		}
		final var now = OffsetDateTime.now(clock);
		final var heartbeatLimit = now.minus(lockAtMostFor);
		final var latestJob = searchReindexJobRepository.findFirstByOrderByCreatedDescIdDesc().orElse(null);
		if (latestJob != null && UNFINISHED.contains(latestJob.statusAt(heartbeatLimit))) {
			builder.status(RESTRICTED).withDetail(REINDEXING, UNFINISHED_REINDEXING);
		}
		if (searchMappingState.updateFailedAt().filter(failedAt -> !rebuiltAfter(latestJob, failedAt)).isPresent()) {
			builder.status(RESTRICTED).withDetail(MAPPING, OUTDATED_MAPPING);
		}
		final var waitLimit = now.minus(unhealthyAfter);
		if (!heldTheRelayAfter(latestJob, heartbeatLimit, waitLimit) && searchIndexQueueRepository.existsPendingCreatedBefore(waitLimit)) {
			builder.status(RESTRICTED).withDetail(RELAY, WAITING_CUSTOMERS);
		}
	}

	/**
	 * A reindexing holds the relay's lock, so a row that came while it ran has waited only since it ended, and the rows
	 * from before it started were deleted by it, or kept by one that failed, which the health already shows.
	 */
	private static boolean heldTheRelayAfter(final SearchReindexJobEntity latestJob, final OffsetDateTime heartbeatLimit, final OffsetDateTime waitLimit) {
		if (latestJob == null) {
			return false;
		}
		final var ended = latestJob.endedAt(heartbeatLimit);
		return ended == null || ended.isAfter(waitLimit);
	}

	/**
	 * A reindexing creates the index with the current mapping, in whichever pod it runs.
	 */
	private static boolean rebuiltAfter(final SearchReindexJobEntity latestJob, final OffsetDateTime failedAt) {
		return latestJob != null && latestJob.getStatus() == COMPLETED && latestJob.getCreated().isAfter(failedAt);
	}

	private void checkOpenSearch(final Health.Builder builder) {
		try {
			final var response = openSearchClient.restClient().performRequest(new Request("GET", "/_cluster/health"));
			final var body = MAPPER.readTree(response.getEntity().getContent());
			final var status = body.path("status").asString();
			builder.withDetail(CLUSTER_NAME, body.path("cluster_name").asString()).withDetail(CLUSTER_STATUS, status);
			if ("red".equals(status)) {
				builder.status(RESTRICTED);
			}
			if (!openSearchClient.indexExists()) {
				builder.status(RESTRICTED).withDetail(INDEX, INDEX_MISSING);
			}
		} catch (final Exception e) {
			// The type only, since the message of a failed request can quote OpenSearch's answer
			builder.status(RESTRICTED).withDetail(ERROR, e.getClass().getSimpleName());
		}
	}
}
