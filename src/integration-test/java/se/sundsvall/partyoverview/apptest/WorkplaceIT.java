package se.sundsvall.partyoverview.apptest;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.jdbc.Sql;
import se.sundsvall.dept44.test.AbstractAppTest;
import se.sundsvall.dept44.test.annotation.wiremock.WireMockAppTestSuite;
import se.sundsvall.partyoverview.Application;

import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.OK;

@WireMockAppTestSuite(files = "classpath:/WorkplaceIT/", classes = Application.class)
@Sql({
	"/db/scripts/truncate.sql",
	"/db/scripts/testdata-customer.sql"
})
class WorkplaceIT extends AbstractAppTest {

	private static final String PATH = "/2281/customers/%s/workplaces%s";
	private static final String SCA = "442530dc-97c7-48af-945f-e684a7211085";
	private static final String RESPONSE_FILE = "response.json";

	@Test
	void test01_getWorkplaces() {
		getWorkplaces(SCA, "", OK);
	}

	@Test
	void test02_getSecondPageOfWorkplaces() {
		getWorkplaces(SCA, "?page=1&size=4", OK);
	}

	@Test
	void test03_privateCustomerHasNoWorkplaces() {
		getWorkplaces("9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e61", "", OK);
	}

	@Test
	void test04_companyWithoutProfileHasNoWorkplaces() {
		getWorkplaces("9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e65", "", OK);
	}

	@Test
	void test05_unknownCustomer() {
		getWorkplaces("9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e69", "", NOT_FOUND);
	}

	@Test
	void test06_workplacesCannotBeSorted() {
		getWorkplaces(SCA, "?sort=name", BAD_REQUEST);
	}

	private void getWorkplaces(final String partyId, final String query, final HttpStatus status) {
		setupCall()
			.withServicePath(PATH.formatted(partyId, query))
			.withHttpMethod(GET)
			// The order of the workplaces is part of the answer
			.withJsonAssertOptions(List.of())
			.withExpectedResponseStatus(status)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse();
	}
}
