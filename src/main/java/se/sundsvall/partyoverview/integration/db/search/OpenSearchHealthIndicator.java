package se.sundsvall.partyoverview.integration.db.search;

import org.elasticsearch.client.Request;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository;
import tools.jackson.databind.json.JsonMapper;

import static se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository.MAX_ATTEMPTS;

/**
 * The health of the search index, which is DOWN when OpenSearch does not answer or is red, when the index is missing,
 * or when a customer in {@code search_index_queue} has failed {@value SearchIndexQueueRepository#MAX_ATTEMPTS} times
 * (§6.2). Only there when the search is turned on.
 * <p>
 * It is part of the overall health, which Spring Boot Admin alerts on, but not of the readiness: the rest of the
 * service works without the search, and taking the pod out of rotation would not bring OpenSearch back.
 */
@Component("openSearch")
@ConditionalOnProperty(name = "spring.jpa.properties.hibernate.search.enabled", havingValue = "true")
public class OpenSearchHealthIndicator implements HealthIndicator {

	private static final String CLUSTER_NAME = "clusterName";
	private static final String CLUSTER_STATUS = "clusterStatus";
	private static final String ERROR = "error";
	private static final String INDEX = "index";
	static final String INDEX_MISSING = "The index is missing, and a reindexing creates it";
	private static final String QUEUE = "queue";
	static final String FAILED_CUSTOMERS = "A customer could not be indexed in " + MAX_ATTEMPTS + " attempts, and stays in search_index_queue until it is marked again or the index is rebuilt";

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private final OpenSearchClient openSearchClient;
	private final SearchIndexQueueRepository searchIndexQueueRepository;

	public OpenSearchHealthIndicator(final OpenSearchClient openSearchClient, final SearchIndexQueueRepository searchIndexQueueRepository) {
		this.openSearchClient = openSearchClient;
		this.searchIndexQueueRepository = searchIndexQueueRepository;
	}

	@Override
	public Health health() {
		final var health = Health.up();
		try {
			final var response = openSearchClient.restClient().performRequest(new Request("GET", "/_cluster/health"));
			final var body = MAPPER.readTree(response.getEntity().getContent());
			final var status = body.path("status").asString();
			health.withDetail(CLUSTER_NAME, body.path("cluster_name").asString()).withDetail(CLUSTER_STATUS, status);
			if ("red".equals(status)) {
				health.down();
			}
			if (!openSearchClient.indexExists()) {
				health.down().withDetail(INDEX, INDEX_MISSING);
			}
		} catch (final Exception e) {
			// The type only, since the message of a failed request can quote OpenSearch's answer
			health.down().withDetail(ERROR, e.getClass().getSimpleName());
		}
		if (searchIndexQueueRepository.existsByAttemptsGreaterThanEqual(MAX_ATTEMPTS)) {
			health.down().withDetail(QUEUE, FAILED_CUSTOMERS);
		}
		return health.build();
	}
}
