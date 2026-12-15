package se.sundsvall.partyoverview.api;

import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.service.PartyRoleService;

import static java.util.stream.Collectors.joining;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;

@ResourceTest
class PartyRoleResourceFailureTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String INVALID_MUNICIPALITY_ID = "bad-municipality-id";
	private static final String SENT_BY = "joe01doe; type=adAccount";
	private static final String VALID_BODY = """
		[{"role": "APPLICANT", "classification": "CUSTOMER"}]""";
	private static final String INVALID_NAMESPACE_MESSAGE = "not a valid namespace. Must be 2-32 characters and can only contain A-Z, a-z, 0-9, - and _";
	private static final String INVALID_CLASSIFICATION_MESSAGE = "must be one of: [CUSTOMER, CONTACT_PERSON, IGNORED]";
	private static final String INVALID_SOURCE_MESSAGE = "not a valid source. Must be 1-64 characters, start with A-Z and can only contain A-Z, 0-9 and _";

	@Autowired
	private PartyRoleService partyRoleServiceMock;

	@Autowired
	private WebTestClient webTestClient;

	@AfterEach
	void verifyNoOtherCalls() {
		verifyNoMoreInteractions(partyRoleServiceMock);
	}

	@Test
	void getPartyRolesWithInvalidMunicipalityId() {
		final var problem = webTestClient.get()
			.uri("/{municipalityId}/party-roles", INVALID_MUNICIPALITY_ID)
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertSingleViolation(problem, "municipalityId", "not a valid municipality ID");
	}

	@Test
	void getSourcePartyRolesWithInvalidMunicipalityId() {
		final var problem = webTestClient.get()
			.uri("/{municipalityId}/party-roles/{source}", INVALID_MUNICIPALITY_ID, "CASE_DATA")
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertSingleViolation(problem, "municipalityId", "not a valid municipality ID");
	}

	/**
	 * The database compares the source without regard to case, so a name in lower case would read and delete the roles of
	 * the configured source.
	 */
	@ParameterizedTest
	@MethodSource("invalidSources")
	void getSourcePartyRolesWithInvalidSource(final String source) {
		final var problem = webTestClient.get()
			.uri("/{municipalityId}/party-roles/{source}", MUNICIPALITY_ID, source)
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertSingleViolation(problem, "source", INVALID_SOURCE_MESSAGE);
	}

	@ParameterizedTest
	@MethodSource("invalidSources")
	void replacePartyRolesWithInvalidSource(final String source) {
		final var problem = webTestClient.put()
			.uri("/{municipalityId}/party-roles/{source}", MUNICIPALITY_ID, source)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.contentType(APPLICATION_JSON)
			.bodyValue("[]")
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertSingleViolation(problem, "source", INVALID_SOURCE_MESSAGE);
	}

	private static Stream<String> invalidSources() {
		return Stream.of("case_data", "Case_Data", "1CASE_DATA", "_CASE_DATA", "CASE-DATA", "A".repeat(65));
	}

	@Test
	void getSourcePartyRolesReturnsTheProblemFromTheService() {
		when(partyRoleServiceMock.getPartyRoles(MUNICIPALITY_ID, "REMOVED_SOURCE")).thenThrow(Problem.notFound("Unknown source 'REMOVED_SOURCE'"));

		webTestClient.get()
			.uri("/{municipalityId}/party-roles/{source}", MUNICIPALITY_ID, "REMOVED_SOURCE")
			.exchange()
			.expectStatus().isNotFound()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).isEqualTo("Unknown source 'REMOVED_SOURCE'"));

		verify(partyRoleServiceMock).getPartyRoles(MUNICIPALITY_ID, "REMOVED_SOURCE");
	}

	@Test
	void replacePartyRolesWithInvalidMunicipalityId() {
		final var problem = replace(INVALID_MUNICIPALITY_ID, SENT_BY, VALID_BODY)
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertSingleViolation(problem, "municipalityId", "not a valid municipality ID");
	}

	@Test
	void replacePartyRolesWithoutSentBy() {
		webTestClient.put()
			.uri("/{municipalityId}/party-roles/{source}", MUNICIPALITY_ID, "CASE_DATA")
			.contentType(APPLICATION_JSON)
			.bodyValue(VALID_BODY)
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).contains(Identifier.HEADER_NAME));
	}

	@ParameterizedTest
	@MethodSource("invalidSentBy")
	void replacePartyRolesWithInvalidSentBy(final String sentBy, final String expectedDetail) {
		replace(MUNICIPALITY_ID, sentBy, VALID_BODY)
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).startsWith(expectedDetail));
	}

	private static Stream<Arguments> invalidSentBy() {
		return Stream.of(
			arguments("joe01doe", "X-Sent-By is missing or cannot be parsed"),
			arguments("a".repeat(256) + "; type=adAccount", "X-Sent-By is longer than 255 characters"));
	}

	@Test
	void replacePartyRolesWithoutBody() {
		webTestClient.put()
			.uri("/{municipalityId}/party-roles/{source}", MUNICIPALITY_ID, "CASE_DATA")
			.header(Identifier.HEADER_NAME, SENT_BY)
			.contentType(APPLICATION_JSON)
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON);
	}

	@ParameterizedTest
	@MethodSource("invalidBodies")
	void replacePartyRolesWithInvalidBody(final String body, final String expectedField, final String expectedMessage) {
		final var problem = replace(MUNICIPALITY_ID, SENT_BY, body)
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertSingleViolation(problem, expectedField, expectedMessage);
	}

	private static Stream<Arguments> invalidBodies() {
		return Stream.of(
			arguments("[null]", "partyRoles[0]", "must not be null"),
			arguments("""
				[{"classification": "CUSTOMER"}]""", "partyRoles[0].role", "must not be null"),
			arguments("""
				[{"role": null, "classification": "CUSTOMER"}]""", "partyRoles[0].role", "must not be null"),
			arguments("""
				[{"role": "%s", "classification": "CUSTOMER"}]""".formatted("A".repeat(65)), "partyRoles[0].role", "size must be between 0 and 64"),
			arguments("""
				[{"namespace": "A", "role": "APPLICANT", "classification": "CUSTOMER"}]""", "partyRoles[0].namespace", INVALID_NAMESPACE_MESSAGE),
			arguments("""
				[{"namespace": "", "role": "APPLICANT", "classification": "CUSTOMER"}]""", "partyRoles[0].namespace", INVALID_NAMESPACE_MESSAGE),
			arguments("""
				[{"role": "APPLICANT"}]""", "partyRoles[0].classification", INVALID_CLASSIFICATION_MESSAGE),
			arguments("""
				[{"role": "APPLICANT", "classification": "UNCLASSIFIED"}]""", "partyRoles[0].classification", INVALID_CLASSIFICATION_MESSAGE),
			arguments("""
				[{"role": "APPLICANT", "classification": "customer"}]""", "partyRoles[0].classification", INVALID_CLASSIFICATION_MESSAGE),
			arguments(rolesBody(10_001), "partyRoles", "size must be between 0 and 10000"));
	}

	private static String rolesBody(final int count) {
		return IntStream.range(0, count)
			.mapToObj(i -> """
				{"role": "R%d", "classification": "CUSTOMER"}""".formatted(i))
			.collect(joining(",", "[", "]"));
	}

	@Test
	void replacePartyRolesReturnsTheProblemFromTheService() {
		doThrow(Problem.badRequest("Unknown source 'CASE_DATA'"))
			.when(partyRoleServiceMock).replacePartyRoles(eq(MUNICIPALITY_ID), eq("CASE_DATA"), any(), eq("joe01doe"));

		replace(MUNICIPALITY_ID, SENT_BY, VALID_BODY)
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).isEqualTo("Unknown source 'CASE_DATA'"));

		verify(partyRoleServiceMock).replacePartyRoles(eq(MUNICIPALITY_ID), eq("CASE_DATA"), any(), eq("joe01doe"));
	}

	private WebTestClient.ResponseSpec replace(final String municipalityId, final String sentBy, final String body) {
		return webTestClient.put()
			.uri("/{municipalityId}/party-roles/{source}", municipalityId, "CASE_DATA")
			.header(Identifier.HEADER_NAME, sentBy)
			.contentType(APPLICATION_JSON)
			.bodyValue(body)
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON);
	}

	private static void assertSingleViolation(final ConstraintViolationProblem problem, final String expectedField, final String expectedMessage) {
		assertThat(problem).isNotNull();
		assertThat(problem.getStatus()).isEqualTo(BAD_REQUEST);
		assertThat(problem.getViolations()).singleElement().satisfies(violation -> {
			assertThat(violation.field()).contains(expectedField);
			assertThat(violation.message()).isEqualTo(expectedMessage);
		});
	}
}
