package se.sundsvall.partyoverview.apptest;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import se.sundsvall.partyoverview.Application;
import se.sundsvall.partyoverview.api.model.ReindexJob;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.MediaType.APPLICATION_JSON;

/**
 * The service with the search turned off, as it is by default (§6.2): no OpenSearch is needed, a search and a
 * reindexing give 503, and the jobs can be read.
 */
@ActiveProfiles("it")
@SpringBootTest(
	webEnvironment = WebEnvironment.RANDOM_PORT,
	classes = Application.class,
	properties = "dept44.rabbitmq.enabled=false")
@AutoConfigureTestRestTemplate
@Sql("/db/scripts/truncate.sql")
class SearchDisabledIT {

	private static final String JOBS = "/search/reindex-jobs";
	private static final String JOB_ID = "7d000000-0000-4000-8000-000000000001";

	@Autowired
	private TestRestTemplate restTemplate;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void theServiceIsHealthyWithoutOpenSearch() {
		final var health = restTemplate.getForEntity("/actuator/health", String.class);

		assertThat(health.getStatusCode()).isEqualTo(OK);
		assertThatJson(health.getBody()).inPath("status").isEqualTo("UP");
		assertThatJson(health.getBody()).inPath("components").isObject().doesNotContainKey("openSearch");
	}

	@Test
	void aReindexingGives503() {
		final var response = restTemplate.exchange(JOBS, POST, new HttpEntity<>(sentBy()), String.class);

		assertThat(response.getStatusCode()).isEqualTo(SERVICE_UNAVAILABLE);
		assertThatJson(response.getBody()).inPath("detail").isEqualTo("The search is not turned on in this environment");
		assertThat(restTemplate.getForEntity(JOBS, ReindexJob[].class).getBody()).isEmpty();
	}

	@Test
	void aSearchGives503() {
		final var headers = new HttpHeaders();
		headers.setContentType(APPLICATION_JSON);

		final var response = restTemplate.exchange("/2281/customers/search", POST, new HttpEntity<>("""
			{"query": "Anna"}""", headers), String.class);

		assertThat(response.getStatusCode()).isEqualTo(SERVICE_UNAVAILABLE);
		assertThatJson(response.getBody()).inPath("detail").isEqualTo("The search is not turned on in this environment");
	}

	@Test
	void theJobsCanBeRead() {
		jdbcTemplate.update("""
			insert into search_reindex_job (id, status, heartbeat, finished, created_by, created)
			values (?, 'COMPLETED', now() - interval 1 day, now() - interval 1 day, 'ann02doe', now() - interval 1 day)""", JOB_ID);

		final var jobs = restTemplate.getForEntity(JOBS, ReindexJob[].class);
		final var job = restTemplate.getForEntity(JOBS + "/" + JOB_ID, ReindexJob.class);

		assertThat(jobs.getStatusCode()).isEqualTo(OK);
		assertThat(jobs.getBody()).extracting(ReindexJob::getId).containsExactly(JOB_ID);
		assertThat(job.getStatusCode()).isEqualTo(OK);
		assertThat(job.getBody().getStatus()).isEqualTo("COMPLETED");
	}

	private static HttpHeaders sentBy() {
		final var headers = new HttpHeaders();
		headers.add("X-Sent-By", "joe01doe; type=adAccount");
		return headers;
	}
}
