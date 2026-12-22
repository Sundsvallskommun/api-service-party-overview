package se.sundsvall.partyoverview.api;

import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;
import se.sundsvall.partyoverview.service.engagement.EngagementService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;

@ResourceTest
class EngagementResourceFailureTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = "81471222-5798-11e9-ae24-57fa13b361e1";
	private static final String ENGAGEMENT_ID = "0d64beb2-3aa9-4a7c-8d5f-a5e1d1b3a6f1";
	private static final String ENGAGEMENTS = "/{municipalityId}/customers/{partyId}/engagements";
	private static final String ENGAGEMENT = ENGAGEMENTS + "/{engagementId}";
	private static final String HISTORY = ENGAGEMENT + "/history";

	@Autowired
	private EngagementService engagementServiceMock;

	@Autowired
	private WebTestClient webTestClient;

	@AfterEach
	void verifyNoOtherCalls() {
		verifyNoMoreInteractions(engagementServiceMock);
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("invalidRequests")
	void invalidRequest(final String uri, final String municipalityId, final String partyId, final String engagementId, final String expectedField, final String expectedMessage) {
		final var problem = webTestClient.get()
			.uri(uri, municipalityId, partyId, engagementId)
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

	private static Stream<Arguments> invalidRequests() {
		final var tooManyNamespaces = IntStream.rangeClosed(1, 11).mapToObj(i -> "namespace=NS" + i).reduce((a, b) -> a + "&" + b).orElseThrow();
		return Stream.of(
			arguments(ENGAGEMENTS, "bad-municipality-id", PARTY_ID, null, "municipalityId", "not a valid municipality ID"),
			arguments(ENGAGEMENTS, MUNICIPALITY_ID, "not-a-uuid", null, "partyId", "not a valid UUID"),
			arguments(ENGAGEMENTS + "?namespace=A", MUNICIPALITY_ID, PARTY_ID, null, "namespaces",
				"not a valid namespace. Must be 2-32 characters and can only contain A-Z, a-z, 0-9, - and _"),
			arguments(ENGAGEMENTS + "?" + tooManyNamespaces, MUNICIPALITY_ID, PARTY_ID, null, "namespaces", "size must be between 0 and 10"),
			arguments(ENGAGEMENTS + "?objectType=CUSTOMER", MUNICIPALITY_ID, PARTY_ID, null, "objectType", "must be one of: [ERRAND, ASSET, CONTRACT]"),
			arguments(ENGAGEMENT, "bad-municipality-id", PARTY_ID, ENGAGEMENT_ID, "municipalityId", "not a valid municipality ID"),
			arguments(ENGAGEMENT, MUNICIPALITY_ID, "not-a-uuid", ENGAGEMENT_ID, "partyId", "not a valid UUID"),
			arguments(ENGAGEMENT, MUNICIPALITY_ID, PARTY_ID, "not-a-uuid", "engagementId", "not a valid UUID"),
			arguments(HISTORY, "bad-municipality-id", PARTY_ID, ENGAGEMENT_ID, "municipalityId", "not a valid municipality ID"),
			arguments(HISTORY, MUNICIPALITY_ID, "not-a-uuid", ENGAGEMENT_ID, "partyId", "not a valid UUID"),
			arguments(HISTORY, MUNICIPALITY_ID, PARTY_ID, "not-a-uuid", "engagementId", "not a valid UUID"));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("disallowedSorts")
	void disallowedSort(final String uri, final String expectedDetail) {
		webTestClient.get()
			.uri(uri, MUNICIPALITY_ID, PARTY_ID, ENGAGEMENT_ID)
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).isEqualTo(expectedDetail));
	}

	private static Stream<Arguments> disallowedSorts() {
		return Stream.of(
			arguments(ENGAGEMENTS + "?sort=title", "The list can only be sorted by sourceCreated, sourceModified"),
			arguments(HISTORY + "?sort=type", "The list can only be sorted by occurred"));
	}

}
