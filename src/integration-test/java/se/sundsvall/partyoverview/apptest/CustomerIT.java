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
import se.sundsvall.dept44.test.AbstractAppTest;
import se.sundsvall.dept44.test.annotation.wiremock.WireMockAppTestSuite;
import se.sundsvall.partyoverview.Application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.logging.LogLevel.TRACE;
import static org.springframework.http.HttpHeaders.CONTENT_TYPE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpStatus.NOT_FOUND;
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
