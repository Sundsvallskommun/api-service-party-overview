package se.sundsvall.partyoverview.apptest;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.jdbc.Sql;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.dept44.test.AbstractAppTest;
import se.sundsvall.dept44.test.annotation.wiremock.WireMockAppTestSuite;
import se.sundsvall.partyoverview.Application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.logging.LogLevel.TRACE;
import static org.springframework.http.HttpHeaders.CONTENT_TYPE;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@WireMockAppTestSuite(files = "classpath:/CustomerIT/", classes = Application.class)
@ExtendWith(OutputCaptureExtension.class)
@Sql({
	"/db/scripts/truncate.sql",
	"/db/scripts/testdata-customer.sql"
})
class CustomerIT extends AbstractAppTest {

	private static final String PATH = "/2281/customers";
	private static final String ANNA = "9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e61";
	private static final String SCA = "442530dc-97c7-48af-945f-e684a7211085";
	/** A contact person at SCA, who is no customer */
	private static final String SIGRID = "9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e62";
	private static final String TEST_TESTSSON = "9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e67";
	/** The sole trader that Test Testsson owns */
	private static final String SOLE_TRADER = "9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e66";
	private static final String CALLER = "joe01doe; type=adAccount";
	private static final String LEGAL_ID = "191212121212";
	private static final String REQUEST_FILE = "request.json";
	private static final String RESPONSE_FILE = "response.json";
	private static final String PAYLOAD_LOGGER = "se.sundsvall.dept44.payload";

	@Autowired
	private LoggingSystem loggingSystem;

	/**
	 * Logbook writes the calls to the payload logger at TRACE. A logger's level holds for the whole JVM, so a test whose
	 * context turns the logger off, as {@code OpenApiSpecificationIT} does, leaves it off for this class when it reuses a
	 * context that started earlier.
	 */
	@BeforeEach
	void logPayloads() {
		loggingSystem.setLogLevel(PAYLOAD_LOGGER, TRACE);
	}

	@Test
	void test02_getCustomerByNamespace() {
		getCustomer(ANNA + "?namespace=CONTACTCENTER");
	}

	@Test
	void test03_getCustomerByTwoNamespaces() {
		getCustomer(ANNA + "?namespace=CONTACTCENTER&namespace=BYGGR");
	}

	@Test
	void test04_getCompanyWithProfileAndContactPersons() {
		getCustomer(SCA);
	}

	@Test
	void test05_getUnknownCustomer() {
		setupCall()
			.withServicePath(PATH + "/9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e69")
			.withHttpMethod(GET)
			.withExpectedResponseStatus(NOT_FOUND)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse();
	}

	@Test
	void test06_lookupPrivateCustomer(final CapturedOutput output) {
		lookup(OK);

		assertNumberIsNotLogged(output);
	}

	@Test
	void test07_lookupSoleTraderWithTheOwnersNumber(final CapturedOutput output) {
		lookup(OK);
		// The owner's number with 10 digits gives the same sole trader
		setupCall()
			.withServicePath(PATH + "/lookup")
			.withHttpMethod(POST)
			.withRequest("request-10-digits.json")
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse();

		assertNumberIsNotLogged(output);
	}

	@Test
	void test08_lookupNumberWithoutPartyId(final CapturedOutput output) {
		lookup(NOT_FOUND);

		assertNumberIsNotLogged(output);
	}

	@Test
	void test09_lookupPartyIdWithoutCustomer() {
		lookup(NOT_FOUND);
	}

	@Test
	void test10_lookupWhenCitizenAnswersWithServerError(final CapturedOutput output) {
		lookup(SERVICE_UNAVAILABLE);

		assertNumberIsNotLogged(output);
	}

	@Test
	void test11_lookupWhenLegalEntityAnswersWithServerError(final CapturedOutput output) {
		lookup(SERVICE_UNAVAILABLE);

		assertNumberIsNotLogged(output);
	}

	/**
	 * Anna is deleted with what she owns, and her technical log can be read after the deletion.
	 */
	@Test
	void test12_deleteCustomer() {
		delete(ANNA);

		getAgain(PATH + "/" + ANNA, NOT_FOUND, "response-customer.json");
		getAgain(PATH + "/" + ANNA + "/technical-log", OK, "response-technical-log.json");
	}

	/**
	 * Sigrid is no customer, but a contact person at SCA, where her row is removed and logged.
	 */
	@Test
	void test13_deleteContactPerson() {
		delete(SIGRID);

		getAgain(PATH + "/" + SCA, OK, "response-customer.json");
		getAgain(PATH + "/" + SCA + "/technical-log", OK, "response-technical-log.json");
	}

	@Test
	void test14_deleteUnknownParty() {
		setupCall()
			.withServicePath(PATH + "/9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e69")
			.withHttpMethod(DELETE)
			.withHeader(Identifier.HEADER_NAME, CALLER)
			.withExpectedResponseStatus(NOT_FOUND)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse();
	}

	@Test
	void test15_deleteCustomerWithoutSentBy() {
		setupCall()
			.withServicePath(PATH + "/" + ANNA)
			.withHttpMethod(DELETE)
			.withExpectedResponseStatus(BAD_REQUEST)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse();

		getAgain(PATH + "/" + ANNA + "?namespace=CONTACTCENTER", OK, "response-customer.json");
	}

	/**
	 * The sole trader that Test Testsson owns is another customer and is kept.
	 */
	@Test
	void test16_deleteOwnerOfSoleTrader() {
		delete(TEST_TESTSSON);

		getAgain(PATH + "/" + SOLE_TRADER, OK, RESPONSE_FILE);
	}

	/**
	 * The sole trader is deleted with its own partyId, as under a request by its owner under the GDPR, and Test Testsson,
	 * who owns it, is kept.
	 */
	@Test
	void test17_deleteSoleTrader() {
		delete(SOLE_TRADER);

		getAgain(PATH + "/" + SOLE_TRADER, NOT_FOUND, "response-sole-trader.json");
		getAgain(PATH + "/" + TEST_TESTSSON, OK, "response-owner.json");
	}

	/**
	 * The call is in the captured output, so the output holds the request log, but the number in the body is not.
	 */
	private static void assertNumberIsNotLogged(final CapturedOutput output) {
		assertThat(output.getAll()).contains(PATH + "/lookup").doesNotContain(LEGAL_ID, LEGAL_ID.substring(2));
	}

	private void getCustomer(final String path) {
		setupCall()
			.withServicePath(PATH + "/" + path)
			.withHttpMethod(GET)
			// The order of addresses, contact details and SNI codes is part of the answer
			.withJsonAssertOptions(List.of())
			.withExpectedResponseStatus(OK)
			.withExpectedResponseHeader(CONTENT_TYPE, List.of(APPLICATION_JSON_VALUE))
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse();
	}

	private void delete(final String partyId) {
		setupCall()
			.withServicePath(PATH + "/" + partyId)
			.withHttpMethod(DELETE)
			.withHeader(Identifier.HEADER_NAME, CALLER)
			.withExpectedResponseStatus(NO_CONTENT)
			.withExpectedResponseBodyIsNull()
			.sendRequestAndVerifyResponse();
	}

	/**
	 * Reads after the test's first call without loading the test's stubs again, since the first call used them and the
	 * read calls nothing.
	 */
	private void getAgain(final String path, final HttpStatus status, final String responseFile) {
		reset().setupPaths()
			.withServicePath(path)
			.withHttpMethod(GET)
			.withJsonAssertOptions(List.of())
			.withExpectedResponseStatus(status)
			.withExpectedResponse(responseFile)
			.sendRequestAndVerifyResponse();
	}

	private void lookup(final HttpStatus status) {
		setupCall()
			.withServicePath(PATH + "/lookup")
			.withHttpMethod(POST)
			.withRequest(REQUEST_FILE)
			.withJsonAssertOptions(List.of())
			.withExpectedResponseStatus(status)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse();
	}
}
