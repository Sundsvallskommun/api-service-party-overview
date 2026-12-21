package se.sundsvall.partyoverview.apptest;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.jdbc.Sql;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.dept44.test.AbstractAppTest;
import se.sundsvall.dept44.test.annotation.wiremock.WireMockAppTestSuite;
import se.sundsvall.partyoverview.Application;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.CONTENT_TYPE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@WireMockAppTestSuite(files = "classpath:/PartyRoleIT/", classes = Application.class)
@Sql({
	"/db/scripts/truncate.sql",
	"/db/scripts/testdata-party-role.sql"
})
class PartyRoleIT extends AbstractAppTest {

	private static final String PATH = "/2281/party-roles";
	private static final String REQUEST_FILE = "request.json";
	private static final String RESPONSE_FILE = "response.json";

	@Test
	void test01_getPartyRoles() {
		verifyPartyRoles();
	}

	@Test
	void test02_replacePartyRoles() {
		replaceSupportManagement();
		verifyPartyRoles();
	}

	@Test
	void test03_replacePartyRolesWithEmptyList() {
		replaceSupportManagement();
		verifyPartyRoles();
	}

	/**
	 * Reads the component and not the whole health, which is DOWN in the tests that have RabbitMQ turned on without a
	 * broker.
	 */
	@Test
	void test04_unclassifiedRoleRestrictsTheHealth() {
		assertThatJson(health("/unclassifiedRole")).isEqualTo("""
			{"status": "RESTRICTED", "details": {"2281": {"SUPPORT_MANAGEMENT": 1}}}""");
		// Either group would be RESTRICTED if the indicator were part of it
		assertThatJson(health("/liveness")).node("status").isEqualTo("UP");
		assertThatJson(health("/readiness")).node("status").isEqualTo("UP");

		replaceSupportManagement();

		assertThatJson(health("/unclassifiedRole")).isEqualTo("""
			{"status": "UP"}""");
	}

	@Test
	void test05_getPartyRolesOfSource() {
		getPartyRolesOf("SUPPORT_MANAGEMENT");
	}

	@Test
	void test06_getPartyRolesOfSourceWithoutRoles() {
		getPartyRolesOf("CONTRACT");
	}

	@Test
	void test07_getPartyRolesOfRemovedSource() {
		getPartyRolesOf("REMOVED_SOURCE");
	}

	@Test
	void test08_getPartyRolesOfUnknownSource() {
		setupCall()
			.withServicePath(PATH + "/UNKNOWN_SOURCE")
			.withHttpMethod(GET)
			.withExpectedResponseStatus(NOT_FOUND)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse();
	}

	@Test
	void test09_replacePartyRolesOfUnknownSource() {
		setupCall()
			.withServicePath(PATH + "/UNKNOWN_SOURCE")
			.withHttpMethod(PUT)
			.withHeader(Identifier.HEADER_NAME, "joe01doe; type=adAccount")
			.withRequest(REQUEST_FILE)
			.withExpectedResponseStatus(BAD_REQUEST)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse();
	}

	private void getPartyRolesOf(final String source) {
		setupCall()
			.withServicePath(PATH + "/" + source)
			.withHttpMethod(GET)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse();
	}

	private void replaceSupportManagement() {
		setupCall()
			.withServicePath(PATH + "/SUPPORT_MANAGEMENT")
			.withHttpMethod(PUT)
			.withHeader(Identifier.HEADER_NAME, "joe01doe; type=adAccount")
			.withRequest(REQUEST_FILE)
			.withExpectedResponseStatus(NO_CONTENT)
			.withExpectedResponseBodyIsNull()
			.sendRequestAndVerifyResponse();
	}

	private void verifyPartyRoles() {
		setupCall()
			.withServicePath(PATH)
			.withHttpMethod(GET)
			.withExpectedResponseStatus(OK)
			.withExpectedResponseHeader(CONTENT_TYPE, List.of(APPLICATION_JSON_VALUE))
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse();
	}

	private String health(final String path) {
		final var response = restTemplate.getForEntity("/actuator/health" + path, String.class);
		assertThat(response.getStatusCode()).isEqualTo(OK);
		return response.getBody();
	}
}
