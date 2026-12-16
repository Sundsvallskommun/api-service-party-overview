package se.sundsvall.partyoverview.apptest;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.jdbc.Sql;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.dept44.test.AbstractAppTest;
import se.sundsvall.dept44.test.annotation.wiremock.WireMockAppTestSuite;
import se.sundsvall.partyoverview.Application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;

/**
 * The technical log over REST, with the rows in {@code testdata-technical-log.sql}: Anna's and another party's in 2281,
 * and Anna's in 2262. The other party is no customer.
 */
@WireMockAppTestSuite(files = "classpath:/TechnicalLogIT/", classes = Application.class)
@ExtendWith(OutputCaptureExtension.class)
@Sql({
	"/db/scripts/truncate.sql",
	"/db/scripts/testdata-technical-log.sql"
})
class TechnicalLogIT extends AbstractAppTest {

	private static final String ANNA = "9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e61";
	private static final String OTHER_PARTY = "9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e70";
	private static final String ANNAS_LOG = "/2281/customers/" + ANNA + "/technical-log";
	private static final String OTHER_PARTYS_LOG = "/2281/customers/" + OTHER_PARTY + "/technical-log";
	private static final String ANNAS_LOG_IN_2262 = "/2262/customers/" + ANNA + "/technical-log";
	private static final String MUNICIPALITY_LOG = "/2281/technical-log";
	private static final String CALLER = "joe01doe; type=adAccount";
	private static final String RESPONSE_FILE = "response.json";

	@Test
	void test01_getPartyTechnicalLog() {
		get(setupCall(), ANNAS_LOG, RESPONSE_FILE);
	}

	@Test
	void test02_getPartyTechnicalLogWithPageAndSort() {
		get(setupCall(), ANNAS_LOG + "?page=1&size=2&sort=created,asc", RESPONSE_FILE);
	}

	/**
	 * Anna's row created at the point in time is kept, as are the other party's rows and Anna's rows in 2262.
	 */
	@Test
	void test03_deletePartyTechnicalLogCreatedBefore() {
		delete(ANNAS_LOG + "?createdBefore=2025-01-01T00:00:00Z");

		getAgain(ANNAS_LOG, "response-anna.json");
		getAgain(OTHER_PARTYS_LOG, "response-other-party.json");
		getAgain(ANNAS_LOG_IN_2262, "response-anna-2262.json");
	}

	@Test
	void test04_deletePartyTechnicalLog() {
		delete(OTHER_PARTYS_LOG);

		getAgain(OTHER_PARTYS_LOG, "response-other-party.json");
		getAgain(ANNAS_LOG, "response-anna.json");
	}

	@Test
	void test05_deleteMunicipalityTechnicalLog(final CapturedOutput output) {
		delete(MUNICIPALITY_LOG + "?createdBefore=2025-06-01T00:00:00Z");

		getAgain(ANNAS_LOG, "response-anna.json");
		getAgain(OTHER_PARTYS_LOG, "response-other-party.json");
		getAgain(ANNAS_LOG_IN_2262, "response-anna-2262.json");
		assertThat(output.getAll())
			.contains("The technical log was deleted over REST by joe01doe; type=adAccount: municipality 2281, createdBefore 2025-06-01T00:00Z, one party: false, rows deleted: 4");
	}

	@Test
	void test06_deleteWithCreatedBeforeInTheFuture() {
		deleteWithBadRequest(MUNICIPALITY_LOG + "?createdBefore=2999-01-01T00:00:00Z", CALLER);

		getAgain(ANNAS_LOG, "response-anna.json");
	}

	@Test
	void test07_deleteMunicipalityTechnicalLogWithoutCreatedBefore() {
		deleteWithBadRequest(MUNICIPALITY_LOG, CALLER);
	}

	@Test
	void test08_deleteWithCreatedBeforeWithoutZone() {
		deleteWithBadRequest(ANNAS_LOG + "?createdBefore=2025-01-01T00:00:00", CALLER);
	}

	@Test
	void test09_deleteWithoutSentBy() {
		deleteWithBadRequest(ANNAS_LOG, null);
	}

	private void delete(final String path) {
		setupCall()
			.withServicePath(path)
			.withHttpMethod(DELETE)
			.withHeader(Identifier.HEADER_NAME, CALLER)
			.withExpectedResponseStatus(NO_CONTENT)
			.withExpectedResponseBodyIsNull()
			.sendRequestAndVerifyResponse();
	}

	private void deleteWithBadRequest(final String path, final String caller) {
		final var call = setupCall()
			.withServicePath(path)
			.withHttpMethod(DELETE);
		if (caller != null) {
			call.withHeader(Identifier.HEADER_NAME, caller);
		}
		call.withExpectedResponseStatus(BAD_REQUEST)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse();
	}

	/**
	 * Reads after the test's first call without loading the test's stubs again, since the first call used them and the
	 * read calls nothing.
	 */
	private void getAgain(final String path, final String responseFile) {
		get(reset().setupPaths(), path, responseFile);
	}

	private static void get(final AbstractAppTest call, final String path, final String responseFile) {
		call.withServicePath(path)
			.withHttpMethod(GET)
			// The order of the rows is part of the answer
			.withJsonAssertOptions(List.of())
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(responseFile)
			.sendRequestAndVerifyResponse();
	}
}
