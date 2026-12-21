package se.sundsvall.partyoverview.api;

import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.service.NoteService;

import static java.util.stream.Collectors.joining;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.IF_MATCH;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.PRECONDITION_REQUIRED;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static se.sundsvall.partyoverview.api.NoteResourceTest.participants;

@ResourceTest
class NoteResourceFailureTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = "81471222-5798-11e9-ae24-57fa13b361e1";
	private static final String NOTE_ID = "3c1d6a0e-5b8f-4f0a-9d2e-6f7a8b9c0d1e";
	private static final String SENT_BY = "joe01doe; type=adAccount";
	private static final String MERGE_PATCH_JSON = "application/merge-patch+json";
	private static final String NOTES = "/{municipalityId}/customers/{partyId}/notes";
	private static final String NOTE = "/{municipalityId}/customers/{partyId}/notes/{noteId}";
	private static final String VALID_BODY = """
		{"body": "Kunden ringde."}""";
	private static final String INVALID_PARTICIPANT = "must have 1-255 characters when it is trimmed, and be a UUID for the type partyId";
	private static final String INVALID_PARTICIPANT_TYPE = "must be one of: [adAccount, partyId, custom]";

	@Autowired
	private NoteService noteServiceMock;

	@Autowired
	private WebTestClient webTestClient;

	@AfterEach
	void verifyNoOtherCalls() {
		verifyNoMoreInteractions(noteServiceMock);
	}

	@ParameterizedTest
	@MethodSource("invalidPaths")
	void getNoteWithInvalidPath(final String municipalityId, final String partyId, final String noteId, final String expectedField) {
		final var problem = webTestClient.get()
			.uri(NOTE, municipalityId, partyId, noteId)
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertThat(problem).isNotNull();
		assertThat(problem.getViolations()).singleElement().satisfies(violation -> assertThat(violation.field()).contains(expectedField));
	}

	@ParameterizedTest
	@MethodSource("invalidPaths")
	void getHistoryWithInvalidPath(final String municipalityId, final String partyId, final String noteId, final String expectedField) {
		final var problem = webTestClient.get()
			.uri(NOTE + "/history", municipalityId, partyId, noteId)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertThat(problem).isNotNull();
		assertThat(problem.getViolations()).singleElement().satisfies(violation -> assertThat(violation.field()).contains(expectedField));
	}

	private static Stream<Arguments> invalidPaths() {
		return Stream.of(
			arguments("bad", PARTY_ID, NOTE_ID, "municipalityId"),
			arguments(MUNICIPALITY_ID, "not-a-uuid", NOTE_ID, "partyId"),
			arguments(MUNICIPALITY_ID, PARTY_ID, "1-1-1-1-1", "noteId"));
	}

	@ParameterizedTest
	@MethodSource("invalidPaths")
	void updateNoteWithInvalidPath(final String municipalityId, final String partyId, final String noteId, final String expectedField) {
		final var problem = webTestClient.patch()
			.uri(NOTE, municipalityId, partyId, noteId)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.header(IF_MATCH, "\"3\"")
			.header("Content-Type", MERGE_PATCH_JSON)
			.bodyValue(VALID_BODY)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertThat(problem).isNotNull();
		assertThat(problem.getViolations()).singleElement().satisfies(violation -> assertThat(violation.field()).contains(expectedField));
	}

	@ParameterizedTest
	@MethodSource("invalidPaths")
	void deleteNoteWithInvalidPath(final String municipalityId, final String partyId, final String noteId, final String expectedField) {
		final var problem = webTestClient.delete()
			.uri(NOTE, municipalityId, partyId, noteId)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.header(IF_MATCH, "\"3\"")
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertThat(problem).isNotNull();
		assertThat(problem.getViolations()).singleElement().satisfies(violation -> assertThat(violation.field()).contains(expectedField));
	}

	@ParameterizedTest
	@MethodSource("invalidCustomerPaths")
	void createNoteWithInvalidPath(final String municipalityId, final String partyId, final String expectedField) {
		final var problem = webTestClient.post()
			.uri(NOTES, municipalityId, partyId)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.contentType(APPLICATION_JSON)
			.bodyValue(VALID_BODY)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertThat(problem).isNotNull();
		assertThat(problem.getViolations()).singleElement().satisfies(violation -> assertThat(violation.field()).contains(expectedField));
	}

	private static Stream<Arguments> invalidCustomerPaths() {
		return Stream.of(
			arguments("bad", PARTY_ID, "municipalityId"),
			arguments(MUNICIPALITY_ID, "not-a-uuid", "partyId"));
	}

	@ParameterizedTest
	@MethodSource("invalidListRequests")
	void getNotesWithInvalidRequest(final String uri, final String municipalityId, final String partyId, final String expectedField) {
		final var problem = webTestClient.get()
			.uri(uri, municipalityId, partyId)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertThat(problem).isNotNull();
		assertThat(problem.getViolations()).singleElement().satisfies(violation -> assertThat(violation.field()).contains(expectedField));
	}

	private static Stream<Arguments> invalidListRequests() {
		final var tooManyNamespaces = IntStream.rangeClosed(1, 11).mapToObj(i -> "namespace=NS" + i).collect(joining("&"));
		return Stream.of(
			arguments(NOTES, "bad", PARTY_ID, "municipalityId"),
			arguments(NOTES, MUNICIPALITY_ID, "not-a-uuid", "partyId"),
			arguments(NOTES + "?namespace=A", MUNICIPALITY_ID, PARTY_ID, "namespace"),
			arguments(NOTES + "?" + tooManyNamespaces, MUNICIPALITY_ID, PARTY_ID, "namespaces"));
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"sort=subject,asc", "sort=occurred,desc"
	})
	void getNotesWithSortThatIsNotAllowed(final String query) {
		webTestClient.get()
			.uri(NOTES + "?" + query, MUNICIPALITY_ID, PARTY_ID)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).isEqualTo("The list can only be sorted by created, modified"));
	}

	@Test
	void getHistoryWithSortThatIsNotAllowed() {
		webTestClient.get()
			.uri(NOTE + "/history?sort=created,desc", MUNICIPALITY_ID, PARTY_ID, NOTE_ID)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).isEqualTo("The list can only be sorted by occurred"));
	}

	@Test
	void createNoteWithoutSentBy() {
		webTestClient.post()
			.uri(NOTES, MUNICIPALITY_ID, PARTY_ID)
			.contentType(APPLICATION_JSON)
			.bodyValue(VALID_BODY)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).contains(Identifier.HEADER_NAME));
	}

	@ParameterizedTest
	@MethodSource("invalidSentBy")
	void createNoteWithInvalidSentBy(final String sentBy, final String expectedDetail) {
		webTestClient.post()
			.uri(NOTES, MUNICIPALITY_ID, PARTY_ID)
			.header(Identifier.HEADER_NAME, sentBy)
			.contentType(APPLICATION_JSON)
			.bodyValue(VALID_BODY)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).startsWith(expectedDetail));
	}

	@ParameterizedTest
	@MethodSource("invalidSentBy")
	void updateNoteWithInvalidSentBy(final String sentBy, final String expectedDetail) {
		webTestClient.patch()
			.uri(NOTE, MUNICIPALITY_ID, PARTY_ID, NOTE_ID)
			.header(Identifier.HEADER_NAME, sentBy)
			.header(IF_MATCH, "\"3\"")
			.header("Content-Type", MERGE_PATCH_JSON)
			.bodyValue(VALID_BODY)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).startsWith(expectedDetail));
	}

	@ParameterizedTest
	@MethodSource("invalidSentBy")
	void deleteNoteWithInvalidSentBy(final String sentBy, final String expectedDetail) {
		webTestClient.delete()
			.uri(NOTE, MUNICIPALITY_ID, PARTY_ID, NOTE_ID)
			.header(Identifier.HEADER_NAME, sentBy)
			.header(IF_MATCH, "\"3\"")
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
	void updateAndDeleteNoteWithoutSentBy() {
		webTestClient.patch()
			.uri(NOTE, MUNICIPALITY_ID, PARTY_ID, NOTE_ID)
			.header(IF_MATCH, "\"3\"")
			.header("Content-Type", MERGE_PATCH_JSON)
			.bodyValue(VALID_BODY)
			.exchange()
			.expectStatus().isBadRequest();
		webTestClient.delete()
			.uri(NOTE, MUNICIPALITY_ID, PARTY_ID, NOTE_ID)
			.header(IF_MATCH, "\"3\"")
			.exchange()
			.expectStatus().isBadRequest();
	}

	@ParameterizedTest
	@MethodSource("invalidBodies")
	void createNoteWithInvalidBody(final String body, final String expectedField, final String expectedMessage) {
		final var problem = webTestClient.post()
			.uri(NOTES, MUNICIPALITY_ID, PARTY_ID)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.contentType(APPLICATION_JSON)
			.bodyValue(body)
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertThat(problem).isNotNull();
		assertThat(problem.getStatus()).isEqualTo(BAD_REQUEST);
		assertThat(problem.getViolations()).singleElement().satisfies(violation -> {
			assertThat(violation.field()).endsWith(expectedField);
			assertThat(violation.message()).isEqualTo(expectedMessage);
		});
	}

	private static Stream<Arguments> invalidBodies() {
		return Stream.of(
			arguments("{}", "body", "must not be blank"),
			arguments("""
				{"body": ""}""", "body", "must not be blank"),
			arguments("""
				{"body": "   "}""", "body", "must not be blank"),
			arguments("""
				{"body": "%s"}""".formatted("b".repeat(10_001)), "body", "size must be between 0 and 10000"),
			arguments("""
				{"body": "b", "subject": "%s"}""".formatted("s".repeat(256)), "subject", "size must be between 0 and 255"),
			arguments("""
				{"body": "b", "namespace": "A"}""", "namespace", "not a valid namespace. Must be 2-32 characters and can only contain A-Z, a-z, 0-9, - and _"),
			arguments("""
				{"body": "b", "participants": %s}""".formatted(participants(51)), "participants", "size must be between 0 and 50"),
			arguments("""
				{"body": "b", "participants": [null]}""", "participants[0]", "must not be null"),
			arguments("""
				{"body": "b", "participants": [{"type": "email", "value": "a@b.se"}]}""", "participants[0].type", INVALID_PARTICIPANT_TYPE),
			arguments("""
				{"body": "b", "participants": [{"type": "adaccount", "value": "joe01doe"}]}""", "participants[0].type", INVALID_PARTICIPANT_TYPE),
			arguments("""
				{"body": "b", "participants": [{"value": "joe01doe"}]}""", "participants[0].type", "must not be null"),
			arguments("""
				{"body": "b", "participants": [{"type": "custom"}]}""", "participants[0].value", "must not be null"),
			arguments("""
				{"body": "b", "participants": [{"type": "custom", "value": ""}]}""", "participants[0].value", INVALID_PARTICIPANT),
			arguments("""
				{"body": "b", "participants": [{"type": "custom", "value": "   "}]}""", "participants[0].value", INVALID_PARTICIPANT),
			arguments("""
				{"body": "b", "participants": [{"type": "custom", "value": "%s"}]}""".formatted("v".repeat(256)), "participants[0].value", INVALID_PARTICIPANT),
			arguments("""
				{"body": "b", "participants": [{"type": "partyId", "value": "joe01doe"}]}""", "participants[0].value", INVALID_PARTICIPANT));
	}

	@Test
	void createNoteWithParticipantValueThatFitsWhenTrimmed() {
		when(noteServiceMock.createNote(eq(MUNICIPALITY_ID), eq(PARTY_ID), any(), any())).thenThrow(Problem.notFound("Neither Citizen nor LegalEntity knows the party"));

		webTestClient.post()
			.uri(NOTES, MUNICIPALITY_ID, PARTY_ID)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.contentType(APPLICATION_JSON)
			.bodyValue("""
				{"body": "b", "participants": [{"type": "custom", "value": " %s "}]}""".formatted("v".repeat(255)))
			.exchange()
			.expectStatus().isNotFound();

		verify(noteServiceMock).createNote(eq(MUNICIPALITY_ID), eq(PARTY_ID), any(), any());
	}

	@Test
	void updateNoteWithJson() {
		webTestClient.patch()
			.uri(NOTE, MUNICIPALITY_ID, PARTY_ID, NOTE_ID)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.header(IF_MATCH, "\"3\"")
			.contentType(APPLICATION_JSON)
			.bodyValue(VALID_BODY)
			.exchange()
			.expectStatus().isEqualTo(415);
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"[]", "\"text\"", "3"
	})
	void updateNoteWithBodyThatIsNoObject(final String body) {
		webTestClient.patch()
			.uri(NOTE, MUNICIPALITY_ID, PARTY_ID, NOTE_ID)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.header(IF_MATCH, "\"3\"")
			.header("Content-Type", MERGE_PATCH_JSON)
			.bodyValue(body)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).isEqualTo("The body must be a JSON object"));
	}

	@Test
	void updateNoteWithoutBody() {
		webTestClient.patch()
			.uri(NOTE, MUNICIPALITY_ID, PARTY_ID, NOTE_ID)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.header(IF_MATCH, "\"3\"")
			.header("Content-Type", MERGE_PATCH_JSON)
			.exchange()
			.expectStatus().isBadRequest();
	}

	@ParameterizedTest
	@MethodSource("missingIfMatch")
	void updateNoteWithoutIfMatch(final String ifMatch) {
		final var request = webTestClient.patch()
			.uri(NOTE, MUNICIPALITY_ID, PARTY_ID, NOTE_ID)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.header("Content-Type", MERGE_PATCH_JSON);
		if (ifMatch != null) {
			request.header(IF_MATCH, ifMatch);
		}
		request.bodyValue(VALID_BODY)
			.exchange()
			.expectStatus().isEqualTo(PRECONDITION_REQUIRED)
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).startsWith("If-Match"));
	}

	@ParameterizedTest
	@MethodSource("missingIfMatch")
	void deleteNoteWithoutIfMatch(final String ifMatch) {
		final var request = webTestClient.method(HttpMethod.DELETE)
			.uri(NOTE, MUNICIPALITY_ID, PARTY_ID, NOTE_ID)
			.header(Identifier.HEADER_NAME, SENT_BY);
		if (ifMatch != null) {
			request.header(IF_MATCH, ifMatch);
		}
		request.exchange()
			.expectStatus().isEqualTo(PRECONDITION_REQUIRED)
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).startsWith("If-Match"));
	}

	/**
	 * Spaces around a header value are no part of it (RFC 9110), and the client refuses to send them, so
	 * {@code ETagsTest} has those values.
	 */
	private static Stream<String> missingIfMatch() {
		return Stream.of(null, "", "*", "*, *");
	}

}
