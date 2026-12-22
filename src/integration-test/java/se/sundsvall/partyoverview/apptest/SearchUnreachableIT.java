package se.sundsvall.partyoverview.apptest;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.partyoverview.Application;
import se.sundsvall.partyoverview.api.model.ReindexJob;
import se.sundsvall.partyoverview.scheduler.SearchIndexRelayScheduler;
import se.sundsvall.partyoverview.service.search.SearchIndexMarker;

import static java.util.concurrent.TimeUnit.SECONDS;
import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpStatus.ACCEPTED;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.MediaType.APPLICATION_JSON;

/**
 * The service with the search turned on and an OpenSearch that cannot be reached (§6.2): the service starts and is
 * ready, the queue is left for later, a search gives 503, and a reindexing fails.
 */
@ActiveProfiles("it")
@SpringBootTest(
	webEnvironment = WebEnvironment.RANDOM_PORT,
	classes = Application.class,
	properties = {
		"spring.jpa.properties.hibernate.search.enabled=true",
		// Nothing listens on port 1, so every connection is refused
		"spring.jpa.properties.hibernate.search.backend.uris=http://localhost:1",
		"dept44.rabbitmq.enabled=false"
	})
@AutoConfigureTestRestTemplate
@Sql("/db/scripts/truncate.sql")
class SearchUnreachableIT {

	private static final String JOBS = "/search/reindex-jobs";
	private static final String CUSTOMER_ID = "c5000000-0000-4000-8000-000000000001";

	@Autowired
	private TestRestTemplate restTemplate;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Autowired
	private SearchIndexMarker searchIndexMarker;

	@Autowired
	private SearchIndexRelayScheduler searchIndexRelayScheduler;

	@Test
	void theServiceIsReadyButTheSearchIsRestricted() {
		final var health = restTemplate.getForEntity("/actuator/health", String.class);

		assertThat(health.getStatusCode()).isEqualTo(OK);
		assertThatJson(health.getBody()).inPath("status").isEqualTo("RESTRICTED");
		assertThatJson(health.getBody()).inPath("components.openSearch.status").isEqualTo("RESTRICTED");
		assertThatJson(health.getBody()).inPath("components.openSearch.details.error").isString().isNotBlank();
		assertThat(restTemplate.getForEntity("/actuator/health/readiness", String.class).getStatusCode()).isEqualTo(OK);
	}

	@Test
	void theRelayLeavesTheQueueWithoutCountingAttempts() {
		transactionTemplate.executeWithoutResult(_ -> searchIndexMarker.mark(CUSTOMER_ID, false));

		await().during(3, SECONDS).atMost(10, SECONDS).until(this::attempts, Map.of(CUSTOMER_ID, 0)::equals);
	}

	@Test
	void theRelaysJobIsRestricted() {
		transactionTemplate.executeWithoutResult(_ -> searchIndexMarker.mark(CUSTOMER_ID, false));

		// A run is skipped while the run after the commit holds the lock
		await().atMost(30, SECONDS).pollInSameThread().untilAsserted(() -> {
			searchIndexRelayScheduler.relay();
			final var health = restTemplate.getForEntity("/actuator/health/dept44CompositeScheduler/search-index-relay", String.class);
			assertThatJson(health.getBody()).inPath("status").isEqualTo("RESTRICTED");
			assertThatJson(health.getBody()).inPath("details.Reason").isString().startsWith("The relay stopped, and the queue is left as it is: ");
		});
	}

	@Test
	void aSearchGives503() {
		final var headers = new HttpHeaders();
		headers.setContentType(APPLICATION_JSON);

		final var response = restTemplate.exchange("/2281/customers/search", POST, new HttpEntity<>("""
			{"query": "Anna"}""", headers), String.class);

		assertThat(response.getStatusCode()).isEqualTo(SERVICE_UNAVAILABLE);
		assertThatJson(response.getBody()).inPath("detail").isEqualTo("The search index cannot be used at the moment");
	}

	@Test
	void aReindexingFails() {
		final var response = restTemplate.exchange(JOBS, POST, new HttpEntity<>(sentBy()), ReindexJob.class);

		assertThat(response.getStatusCode()).isEqualTo(ACCEPTED);
		final var job = await().atMost(60, SECONDS)
			.until(() -> restTemplate.getForEntity(JOBS + "/" + response.getBody().getId(), ReindexJob.class).getBody(), j -> !"RUNNING".equals(j.getStatus()));
		assertThat(job.getStatus()).isEqualTo("FAILED");
		assertThat(job.getFinished()).isNotNull();
	}

	private Map<String, Integer> attempts() {
		final var attempts = new HashMap<String, Integer>();
		jdbcTemplate.query("select customer_id, attempts from search_index_queue", (RowCallbackHandler) row -> attempts.put(row.getString(1), row.getInt(2)));
		return attempts;
	}

	private static HttpHeaders sentBy() {
		final var headers = new HttpHeaders();
		headers.add("X-Sent-By", "joe01doe; type=adAccount");
		return headers;
	}
}
