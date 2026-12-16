package se.sundsvall.partyoverview.apptest;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.dept44.test.AbstractAppTest;
import se.sundsvall.dept44.test.annotation.wiremock.WireMockAppTestSuite;
import se.sundsvall.partyoverview.Application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.logging.LogLevel.TRACE;
import static org.springframework.http.HttpHeaders.IF_MATCH;
import static org.springframework.http.HttpHeaders.LOCATION;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.PRECONDITION_FAILED;
import static org.springframework.http.HttpStatus.PRECONDITION_REQUIRED;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.HttpStatus.UNSUPPORTED_MEDIA_TYPE;
import static org.springframework.http.MediaType.APPLICATION_JSON;

/**
 * The notes over REST, with Anna's notes from {@code testdata-note.sql}, and Citizen and LegalEntity in WireMock for a
 * party that is no customer.
 */
@WireMockAppTestSuite(files = "classpath:/NoteIT/", classes = Application.class)
@ExtendWith(OutputCaptureExtension.class)
@Sql({
	"/db/scripts/truncate.sql",
	"/db/scripts/testdata-customer.sql",
	"/db/scripts/testdata-note.sql"
})
class NoteIT extends AbstractAppTest {

	private static final String CUSTOMERS = "/2281/customers/";
	private static final String ANNA = "9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e61";
	private static final String TEST_TESTSSON = "9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e67";
	private static final String NEW_PERSON = "9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e70";
	private static final String UNKNOWN_PARTY = "9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e71";
	private static final String PARTY_WHEN_CITIZEN_FAILS = "9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e72";
	private static final String ANNAS_NOTES = CUSTOMERS + ANNA + "/notes";
	private static final String CHANGED_NOTE = ANNAS_NOTES + "/5e000000-0000-4000-8000-000000000001";
	private static final String BYGGR_NOTE = ANNAS_NOTES + "/5e000000-0000-4000-8000-000000000002";
	private static final MediaType MERGE_PATCH_JSON = MediaType.valueOf("application/merge-patch+json");
	private static final String CALLER = "joe01doe; type=adAccount";
	private static final String REQUEST_FILE = "request.json";
	private static final String RESPONSE_FILE = "response.json";
	private static final String PAYLOAD_LOGGER = "se.sundsvall.dept44.payload";

	@Autowired
	private LoggingSystem loggingSystem;

	@Test
	void test01_getNotes() {
		get(ANNAS_NOTES, OK, RESPONSE_FILE);
	}

	@Test
	void test02_getNotesByNamespace() {
		get(ANNAS_NOTES + "?namespace=CONTACTCENTER", OK, RESPONSE_FILE);
	}

	@Test
	void test03_getNote() {
		final var headers = setupCall()
			.withServicePath(CHANGED_NOTE)
			.withHttpMethod(GET)
			.withJsonAssertOptions(List.of())
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse()
			.getResponseHeaders();

		assertThat(headers.getETag()).isEqualTo("\"3\"");
	}

	@Test
	void test04_getNoteOfAnotherCustomer() {
		get(CUSTOMERS + TEST_TESTSSON + "/notes/5e000000-0000-4000-8000-000000000001", NOT_FOUND, RESPONSE_FILE);
	}

	@Test
	void test05_getHistory() {
		get(CHANGED_NOTE + "/history", OK, RESPONSE_FILE);
	}

	@Test
	void test06_createNote() {
		final var headers = setupCall()
			.withServicePath(ANNAS_NOTES)
			.withHttpMethod(POST)
			.withHeader(Identifier.HEADER_NAME, CALLER)
			.withRequest(REQUEST_FILE)
			.withJsonAssertOptions(List.of())
			.withExpectedResponseStatus(CREATED)
			.withExpectedResponseHeader(LOCATION, List.of(ANNAS_NOTES + "/[0-9a-f-]{36}"))
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse()
			.getResponseHeaders();

		assertThat(headers.getETag()).isEqualTo("\"0\"");
		getAgain(headers.getLocation().getPath(), OK, RESPONSE_FILE);
	}

	/**
	 * The payload log is on TRACE and has the calls, but not the note's text, since every value in a body is masked
	 * unless {@code logbook.body-filters.allowlist.paths} lists it.
	 */
	@Test
	void test07_createNoteOnNewPrivateCustomer(final CapturedOutput output) {
		loggingSystem.setLogLevel(PAYLOAD_LOGGER, TRACE);

		post(CUSTOMERS + NEW_PERSON + "/notes", CREATED);

		getAgain(CUSTOMERS + NEW_PERSON, OK, "response-customer.json");
		assertThat(output.getAll()).contains(CUSTOMERS).doesNotContain("Sven ringde");
	}

	@Test
	void test08_createNoteOnUnknownParty() {
		post(CUSTOMERS + UNKNOWN_PARTY + "/notes", NOT_FOUND);

		getAgain(CUSTOMERS + UNKNOWN_PARTY, NOT_FOUND, "response-customer.json");
	}

	@Test
	void test09_createNoteWhenCitizenAnswersWithServerError() {
		post(CUSTOMERS + PARTY_WHEN_CITIZEN_FAILS + "/notes", SERVICE_UNAVAILABLE);

		getAgain(CUSTOMERS + PARTY_WHEN_CITIZEN_FAILS, NOT_FOUND, "response-customer.json");
	}

	@Test
	void test10_updateNote() {
		final var headers = setupCall()
			.withServicePath(CHANGED_NOTE)
			.withHttpMethod(PATCH)
			.withContentType(MERGE_PATCH_JSON)
			.withHeader(Identifier.HEADER_NAME, "the-chat-bot; type=custom")
			.withHeader(IF_MATCH, "W/\"2\", \"3\"")
			.withRequest(REQUEST_FILE)
			.withJsonAssertOptions(List.of())
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse()
			.getResponseHeaders();

		assertThat(headers.getETag()).isEqualTo("\"4\"");
		getAgain(CHANGED_NOTE + "/history", OK, "response-history.json");
	}

	@Test
	void test11_updateNoteWithAnotherVersion() {
		patch("\"2\", W/\"5\"", PRECONDITION_FAILED);

		getAgain(CHANGED_NOTE, OK, "response-get.json");
	}

	@Test
	void test12_updateNoteWithoutIfMatch() {
		patch(null, PRECONDITION_REQUIRED);
	}

	@Test
	void test13_updateNoteWithJson() {
		setupCall()
			.withServicePath(CHANGED_NOTE)
			.withHttpMethod(PATCH)
			.withContentType(APPLICATION_JSON)
			.withHeader(Identifier.HEADER_NAME, CALLER)
			.withHeader(IF_MATCH, "\"3\"")
			.withRequest(REQUEST_FILE)
			.withExpectedResponseStatus(UNSUPPORTED_MEDIA_TYPE)
			.sendRequestAndVerifyResponse();
	}

	@Test
	void test14_deleteNote() {
		setupCall()
			.withServicePath(BYGGR_NOTE)
			.withHttpMethod(DELETE)
			.withHeader(Identifier.HEADER_NAME, CALLER)
			.withHeader(IF_MATCH, "W/\"0\"")
			.withExpectedResponseStatus(NO_CONTENT)
			.withExpectedResponseBodyIsNull()
			.sendRequestAndVerifyResponse();

		getAgain(BYGGR_NOTE, NOT_FOUND, RESPONSE_FILE);
	}

	private void post(final String path, final HttpStatus status) {
		setupCall()
			.withServicePath(path)
			.withHttpMethod(POST)
			.withHeader(Identifier.HEADER_NAME, CALLER)
			.withRequest(REQUEST_FILE)
			.withExpectedResponseStatus(status)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse();
	}

	private void patch(final String ifMatch, final HttpStatus status) {
		final var call = setupCall()
			.withServicePath(CHANGED_NOTE)
			.withHttpMethod(PATCH)
			.withContentType(MERGE_PATCH_JSON)
			.withHeader(Identifier.HEADER_NAME, CALLER);
		if (ifMatch != null) {
			call.withHeader(IF_MATCH, ifMatch);
		}
		call.withRequest(REQUEST_FILE)
			.withExpectedResponseStatus(status)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse();
	}

	private void get(final String path, final HttpStatus status, final String responseFile) {
		read(setupCall(), path, status, responseFile);
	}

	/**
	 * Reads after the test's first call without loading the test's stubs again, since the first call used them and the
	 * read calls nothing.
	 */
	private void getAgain(final String path, final HttpStatus status, final String responseFile) {
		read(reset().setupPaths(), path, status, responseFile);
	}

	private static void read(final AbstractAppTest call, final String path, final HttpStatus status, final String responseFile) {
		call.withServicePath(path)
			.withHttpMethod(GET)
			// The order of the notes, their participants and the history is part of the answer
			.withJsonAssertOptions(List.of())
			.withExpectedResponseStatus(status)
			.withExpectedResponse(responseFile)
			.sendRequestAndVerifyResponse();
	}
}
