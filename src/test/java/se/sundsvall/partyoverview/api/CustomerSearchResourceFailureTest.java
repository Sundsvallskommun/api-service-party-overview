package se.sundsvall.partyoverview.api;

import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;
import se.sundsvall.partyoverview.service.search.CustomerSearchService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;

@ResourceTest
@ExtendWith(OutputCaptureExtension.class)
class CustomerSearchResourceFailureTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PATH = "/{municipalityId}/customers/search";
	private static final String QUERY = """
		{"query": "Anna"}""";
	/** A word of the queries that must not be in an answer or in the log. */
	private static final String SECRET = "Hemlig";

	@Autowired
	private CustomerSearchService customerSearchServiceMock;

	@Autowired
	private WebTestClient webTestClient;

	@AfterEach
	void verifyNoOtherCalls() {
		verifyNoMoreInteractions(customerSearchServiceMock);
	}

	@ParameterizedTest(name = "{1}: {2}")
	@MethodSource("invalidBodies")
	void searchWithInvalidBody(final String body, final String expectedField, final String expectedMessage, final CapturedOutput output) {
		final var problem = webTestClient.post()
			.uri(PATH, MUNICIPALITY_ID)
			.contentType(APPLICATION_JSON)
			.bodyValue(body)
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		assertThat(problem).contains(expectedField, expectedMessage).doesNotContain(SECRET);
		assertThat(output.getAll()).doesNotContain(SECRET);
	}

	private static Stream<Arguments> invalidBodies() {
		return Stream.of(
			arguments("{}", "query", "must not be blank"),
			arguments("""
				{"query": " "}""", "query", "must not be blank"),
			arguments("""
				{"query": "%s"}""".formatted(SECRET.repeat(43)), "query", "size must be between 0 and 255"),
			arguments("""
				{"query": "%s", "partyType": "COMPANY"}""".formatted(SECRET), "partyType", "must be one of: [PRIVATE, ENTERPRISE]"));
	}

	@Test
	void searchWithoutBody() {
		webTestClient.post()
			.uri(PATH, MUNICIPALITY_ID)
			.contentType(APPLICATION_JSON)
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON);
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("invalidParameters")
	void searchWithInvalidParameter(final String uri, final String municipalityId, final String expectedField, final String expectedMessage) {
		final var problem = webTestClient.post()
			.uri(uri, municipalityId)
			.contentType(APPLICATION_JSON)
			.bodyValue(QUERY)
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertThat(problem).isNotNull();
		assertThat(problem.getStatus()).isEqualTo(BAD_REQUEST);
		assertThat(problem.getViolations()).singleElement().satisfies(violation -> {
			assertThat(violation.field()).contains(expectedField);
			assertThat(violation.message()).isEqualTo(expectedMessage);
		});
	}

	private static Stream<Arguments> invalidParameters() {
		final var elevenNamespaces = String.join("&", IntStream.rangeClosed(1, 11).mapToObj(n -> "namespace=NS" + n).toList());
		return Stream.of(
			arguments(PATH, "bad-municipality-id", "municipalityId", "not a valid municipality ID"),
			arguments(PATH + "?namespace=A", MUNICIPALITY_ID, "namespaces", "not a valid namespace. Must be 2-32 characters and can only contain A-Z, a-z, 0-9, - and _"),
			arguments(PATH + "?" + elevenNamespaces, MUNICIPALITY_ID, "namespaces", "size must be between 0 and 10"));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("invalidPages")
	void searchWithInvalidPage(final String uri, final String expectedDetail) {
		webTestClient.post()
			.uri(uri, MUNICIPALITY_ID)
			.contentType(APPLICATION_JSON)
			.bodyValue(QUERY)
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).isEqualTo(expectedDetail));
	}

	private static Stream<Arguments> invalidPages() {
		return Stream.of(
			arguments(PATH + "?sort=partyType", "The list can only be sorted by name"),
			arguments(PATH + "?sort=id", "The list can only be sorted by name"));
	}
}
