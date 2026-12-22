package se.sundsvall.partyoverview.apptest;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import se.sundsvall.partyoverview.Application;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.GATEWAY_TIMEOUT;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.MediaType.APPLICATION_JSON;

/**
 * The customer search when OpenSearch fails (§6.2), with a WireMock server in OpenSearch's place, so that each answer
 * can be chosen. The query and OpenSearch's reason, which can quote it, are neither in the answer nor in the log.
 */
@ActiveProfiles("it")
@SpringBootTest(
	webEnvironment = WebEnvironment.RANDOM_PORT,
	classes = Application.class,
	properties = {
		"spring.jpa.properties.hibernate.search.enabled=true",
		"search.timeout=PT1S",
		"dept44.rabbitmq.enabled=false"
	})
@AutoConfigureTestRestTemplate
@ExtendWith(OutputCaptureExtension.class)
class CustomerSearchFailureIT {

	private static final String SEARCH = "/customer-read/_search";
	/** The query, which OpenSearch's answers also give as their reason. */
	private static final String QUERY = "Hemlighetsmakeri";
	private static final WireMockServer OPEN_SEARCH = new WireMockServer(options().dynamicPort());

	static {
		OPEN_SEARCH.start();
	}

	@Autowired
	private TestRestTemplate restTemplate;

	@DynamicPropertySource
	static void openSearch(final DynamicPropertyRegistry registry) {
		registry.add("spring.jpa.properties.hibernate.search.backend.uris", OPEN_SEARCH::baseUrl);
	}

	@AfterAll
	static void stopOpenSearch() {
		OPEN_SEARCH.stop();
	}

	@BeforeEach
	void resetOpenSearch() {
		OPEN_SEARCH.resetAll();
	}

	@Test
	void aSearchThatOpenSearchDoesNotAnswerInTimeGives504(final CapturedOutput output) {
		openSearchAnswers(aResponse().withStatus(200).withFixedDelay(3_000).withHeader("Content-Type", "application/json").withBody("""
			{"took": 1, "timed_out": false, "hits": {"total": {"value": 0, "relation": "eq"}, "hits": []}}"""));

		final var response = search();

		assertThat(response.getStatusCode()).isEqualTo(GATEWAY_TIMEOUT);
		assertThatJson(response.getBody()).inPath("detail").isEqualTo("The search index did not answer in time");
		assertThat(output.getAll()).contains("A search was stopped, since OpenSearch did not answer in time").doesNotContain(QUERY);
	}

	@Test
	void aServerErrorGives503(final CapturedOutput output) {
		openSearchAnswers(failure(500, "exception"));

		assertUnavailable(search());
		assertThat(output.getAll()).contains("A search could not use OpenSearch, which gives 503", "status 500").doesNotContain(QUERY);
	}

	@Test
	void tooManyRequestsGive503(final CapturedOutput output) {
		openSearchAnswers(failure(429, "rejected_execution_exception"));

		assertUnavailable(search());
		assertThat(output.getAll()).contains("status 429").doesNotContain(QUERY);
	}

	@Test
	void aClusterBlockGives503(final CapturedOutput output) {
		openSearchAnswers(failure(403, "cluster_block_exception"));

		assertUnavailable(search());
		assertThat(output.getAll()).contains("cluster_block_exception").doesNotContain(QUERY);
	}

	@Test
	void aRefusedQueryGives400WithoutOpenSearchsReason(final CapturedOutput output) {
		openSearchAnswers(failure(400, "illegal_argument_exception"));

		final var response = search();

		assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
		assertThatJson(response.getBody()).inPath("detail").isEqualTo("The search index cannot run the query. Search with fewer words or namespaces");
		assertThat(response.getBody()).doesNotContain(QUERY, "illegal_argument_exception");
		assertThat(output.getAll()).contains("OpenSearch refused a search, which gives 400", "illegal_argument_exception").doesNotContain(QUERY);
	}

	private ResponseEntity<String> search() {
		final var headers = new HttpHeaders();
		headers.setContentType(APPLICATION_JSON);
		return restTemplate.exchange("/2281/customers/search", POST, new HttpEntity<>("""
			{"query": "%s"}""".formatted(QUERY), headers), String.class);
	}

	private static void openSearchAnswers(final ResponseDefinitionBuilder answer) {
		OPEN_SEARCH.stubFor(post(urlPathEqualTo(SEARCH)).willReturn(answer));
	}

	/**
	 * An answer as OpenSearch gives it for a failure, with the query as the reason.
	 */
	private static ResponseDefinitionBuilder failure(final int status, final String type) {
		return aResponse().withStatus(status).withHeader("Content-Type", "application/json").withBody("""
			{"error": {"type": "%s", "reason": "%s"}, "status": %d}""".formatted(type, QUERY, status));
	}

	private static void assertUnavailable(final ResponseEntity<String> response) {
		assertThat(response.getStatusCode()).isEqualTo(SERVICE_UNAVAILABLE);
		assertThatJson(response.getBody()).inPath("detail").isEqualTo("The search index cannot be used at the moment");
		assertThat(response.getBody()).doesNotContain(QUERY);
	}
}
