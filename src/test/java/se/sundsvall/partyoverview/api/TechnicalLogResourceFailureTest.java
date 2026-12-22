package se.sundsvall.partyoverview.api;

import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.service.technicallog.TechnicalLogService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;

@ResourceTest
class TechnicalLogResourceFailureTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = "81471222-5798-11e9-ae24-57fa13b361e1";
	private static final String SENT_BY = "joe01doe; type=adAccount";
	private static final String PARTY_LOG = "/{municipalityId}/customers/{partyId}/technical-log";
	private static final String MUNICIPALITY_LOG = "/{municipalityId}/technical-log";

	@Autowired
	private TechnicalLogService technicalLogServiceMock;

	@Autowired
	private WebTestClient webTestClient;

	@AfterEach
	void verifyNoOtherCalls() {
		verifyNoInteractions(technicalLogServiceMock);
	}

	@Test
	void deleteWithoutSentBy() {
		webTestClient.delete()
			.uri(PARTY_LOG, MUNICIPALITY_ID, PARTY_ID)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).contains(Identifier.HEADER_NAME));
		webTestClient.delete()
			.uri(MUNICIPALITY_LOG + "?createdBefore=2021-01-01T00:00:00Z", MUNICIPALITY_ID)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).contains(Identifier.HEADER_NAME));
	}

	@ParameterizedTest
	@MethodSource("invalidSentBy")
	void deleteWithInvalidSentBy(final String sentBy, final String expectedDetail) {
		webTestClient.delete()
			.uri(PARTY_LOG, MUNICIPALITY_ID, PARTY_ID)
			.header(Identifier.HEADER_NAME, sentBy)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).startsWith(expectedDetail));
		webTestClient.delete()
			.uri(MUNICIPALITY_LOG + "?createdBefore=2021-01-01T00:00:00Z", MUNICIPALITY_ID)
			.header(Identifier.HEADER_NAME, sentBy)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).startsWith(expectedDetail));
	}

	private static Stream<Arguments> invalidSentBy() {
		return Stream.of(
			arguments("joe01doe", "X-Sent-By is missing or cannot be parsed"),
			arguments("a".repeat(256) + "; type=adAccount", "X-Sent-By is longer than 255 characters"));
	}

	@Test
	void deleteMunicipalityTechnicalLogWithoutCreatedBefore() {
		webTestClient.delete()
			.uri(MUNICIPALITY_LOG, MUNICIPALITY_ID)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).contains("createdBefore"));
	}

	/**
	 * A point in time must have a zone. The value with a + that is not encoded reaches the service as a space.
	 */
	@ParameterizedTest
	@ValueSource(strings = {
		"2021-01-01", "2021-01-01T00:00:00", "2021-01-01T00:00:00+01:00", "2021-01-01 00:00:00Z", "20210101T000000Z", "yesterday", "", " "
	})
	void deleteWithCreatedBeforeInAnotherFormat(final String createdBefore) {
		webTestClient.delete()
			.uri(PARTY_LOG + "?createdBefore=" + createdBefore, MUNICIPALITY_ID, PARTY_ID)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).contains("createdBefore"));
		webTestClient.delete()
			.uri(MUNICIPALITY_LOG + "?createdBefore=" + createdBefore, MUNICIPALITY_ID)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).contains("createdBefore"));
	}

	@Test
	void getPartyTechnicalLogWithSortThatIsNotAllowed() {
		webTestClient.get()
			.uri(PARTY_LOG + "?sort=outcome,asc", MUNICIPALITY_ID, PARTY_ID)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).isEqualTo("The list can only be sorted by created"));
	}

	@ParameterizedTest
	@MethodSource("invalidPaths")
	void getAndDeleteWithInvalidPath(final String municipalityId, final String partyId, final String expectedField) {
		assertSingleViolation(webTestClient.get().uri(PARTY_LOG, municipalityId, partyId).exchange(), expectedField);
		assertSingleViolation(webTestClient.delete().uri(PARTY_LOG, municipalityId, partyId).header(Identifier.HEADER_NAME, SENT_BY).exchange(), expectedField);
	}

	private static Stream<Arguments> invalidPaths() {
		return Stream.of(
			arguments("bad-municipality-id", PARTY_ID, "municipalityId"),
			arguments(MUNICIPALITY_ID, "not-a-uuid", "partyId"));
	}

	@Test
	void deleteMunicipalityTechnicalLogWithInvalidMunicipalityId() {
		assertSingleViolation(webTestClient.delete()
			.uri(MUNICIPALITY_LOG + "?createdBefore=2021-01-01T00:00:00Z", "bad-municipality-id")
			.header(Identifier.HEADER_NAME, SENT_BY)
			.exchange(), "municipalityId");
	}

	private static void assertSingleViolation(final WebTestClient.ResponseSpec response, final String expectedField) {
		final var problem = response
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertThat(problem).isNotNull();
		assertThat(problem.getViolations()).singleElement().satisfies(violation -> assertThat(violation.field()).contains(expectedField));
	}
}
