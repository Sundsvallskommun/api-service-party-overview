package se.sundsvall.partyoverview.api;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.service.search.SearchReindexService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;

@ResourceTest
class SearchIndexResourceFailureTest {

	private static final String JOB_ID = "7d4c2b1a-3e5f-4a6b-8c7d-9e0f1a2b3c4d";

	@Autowired
	private SearchReindexService searchReindexServiceMock;

	@Autowired
	private WebTestClient webTestClient;

	@AfterEach
	void verifyNoOtherCalls() {
		verifyNoMoreInteractions(searchReindexServiceMock);
	}

	@Test
	void createReindexJobWithoutSentBy() {
		webTestClient.post()
			.uri("/search/reindex-jobs")
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).contains(Identifier.HEADER_NAME));
	}

	@Test
	void createReindexJobWithSentByThatCannotBeParsed() {
		webTestClient.post()
			.uri("/search/reindex-jobs")
			.header(Identifier.HEADER_NAME, "joe01doe")
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).startsWith("X-Sent-By is missing or cannot be parsed"));
	}

	@Test
	void getReindexJobWithInvalidId() {
		webTestClient.get()
			.uri("/search/reindex-jobs/{jobId}", "not-a-uuid")
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(ConstraintViolationProblem.class)
			.value(problem -> assertThat(problem.getViolations()).singleElement()
				.satisfies(violation -> assertThat(violation.field()).contains("jobId")));
	}

}
