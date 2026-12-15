package se.sundsvall.partyoverview.apptest;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.jdbc.Sql;
import se.sundsvall.dept44.test.AbstractAppTest;
import se.sundsvall.dept44.test.annotation.wiremock.WireMockAppTestSuite;
import se.sundsvall.partyoverview.Application;

import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.OK;

@WireMockAppTestSuite(files = "classpath:/EngagementIT/", classes = Application.class)
@Sql({
	"/db/scripts/truncate.sql",
	"/db/scripts/testdata-customer.sql",
	"/db/scripts/testdata-engagement.sql"
})
class EngagementIT extends AbstractAppTest {

	private static final String ANNA = "/2281/customers/9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e61";
	private static final String ENGAGEMENTS = ANNA + "/engagements";
	private static final String SNOW_CLEARING = ENGAGEMENTS + "/1e000000-0000-4000-8000-000000000001";
	private static final String SCA_ENGAGEMENTS = "/2281/customers/442530dc-97c7-48af-945f-e684a7211085/engagements";
	private static final String RESPONSE_FILE = "response.json";

	@Test
	void test02_getEngagementsByNamespace() {
		get(ENGAGEMENTS + "?namespace=CONTACTCENTER");
	}

	@Test
	void test03_getEngagementsByObjectType() {
		get(ENGAGEMENTS + "?objectType=ERRAND&namespace=BYGGR");
	}

	@Test
	void test04_getEngagementsSortedBySourceCreated() {
		get(ENGAGEMENTS + "?sort=sourceCreated,asc&size=2&page=1");
	}

	@Test
	void test05_getEngagementsWithTooLargePage() {
		get(ENGAGEMENTS + "?size=500");
	}

	@Test
	void test07_getEngagement() {
		get(SNOW_CLEARING);
	}

	@Test
	void test08_getEngagementOfAnotherCustomer() {
		get(ENGAGEMENTS + "/1e000000-0000-4000-8000-000000000005", NOT_FOUND);
	}

	@Test
	void test09_getHistory() {
		get(SNOW_CLEARING + "/history?size=2");
	}

	@Test
	void test10_getHistoryOfEngagementOfAnotherCustomer() {
		get(ENGAGEMENTS + "/1e000000-0000-4000-8000-000000000005/history", NOT_FOUND);
	}

	@Test
	void test11_customerDoesNotShowTheEngagementsContactDetails() {
		get(ANNA);
	}

	@Test
	void test12_getEngagementOfCompany() {
		get(SCA_ENGAGEMENTS + "/1e000000-0000-4000-8000-000000000005");
	}

	@Test
	void test13_getEngagementsPageBetweenEqualSourceModified() {
		// The first two engagements share sourceModified, and the page ends between them
		get(ENGAGEMENTS + "?size=1&page=1");
	}

	@Test
	void test14_getEngagementsByObjectTypeInAllNamespaces() {
		get(ENGAGEMENTS + "?objectType=ERRAND");
	}

	@Test
	void test15_getEngagementsByObjectTypeAndNamespaceWithTheGlobalOnes() {
		// SCA's global asset is shown, but not its global contract or its errand in CONTACTCENTER
		get(SCA_ENGAGEMENTS + "?objectType=ASSET&namespace=CONTACTCENTER");
	}

	private void get(final String path) {
		get(path, OK);
	}

	private void get(final String path, final HttpStatus status) {
		setupCall()
			.withServicePath(path)
			.withHttpMethod(GET)
			// The order of the engagements and the history is part of the answer
			.withJsonAssertOptions(List.of())
			.withExpectedResponseStatus(status)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse();
	}
}
