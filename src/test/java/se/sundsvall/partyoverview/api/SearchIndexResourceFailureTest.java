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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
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
	void createReindexJobWhenTheLockIsTaken() {
		when(searchReindexServiceMock.start("joe01doe")).thenThrow(Problem.valueOf(CONFLICT, "A reindexing is already running"));

		webTestClient.post()
			.uri("/search/reindex-jobs")
			.header(Identifier.HEADER_NAME, "joe01doe; type=adAccount")
			.exchange()
			.expectStatus().isEqualTo(CONFLICT)
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).isEqualTo("A reindexing is already running"));

		verify(searchReindexServiceMock).start("joe01doe");
	}

	@Test
	void createReindexJobWhenTheSearchIsTurnedOff() {
		when(searchReindexServiceMock.start("joe01doe")).thenThrow(Problem.valueOf(SERVICE_UNAVAILABLE, "The search is not turned on in this environment"));

		webTestClient.post()
			.uri("/search/reindex-jobs")
			.header(Identifier.HEADER_NAME, "joe01doe; type=adAccount")
			.exchange()
			.expectStatus().isEqualTo(SERVICE_UNAVAILABLE)
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON);

		verify(searchReindexServiceMock).start("joe01doe");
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

	@Test
	void getReindexJobThatIsMissing() {
		when(searchReindexServiceMock.getJob(JOB_ID)).thenThrow(Problem.valueOf(NOT_FOUND, "The reindexing job was not found"));

		webTestClient.get()
			.uri("/search/reindex-jobs/{jobId}", JOB_ID)
			.exchange()
			.expectStatus().isNotFound()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON);

		verify(searchReindexServiceMock).getJob(JOB_ID);
	}
}
