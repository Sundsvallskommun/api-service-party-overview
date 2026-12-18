package se.sundsvall.partyoverview.api;

import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.api.model.ReindexJob;
import se.sundsvall.partyoverview.service.search.SearchReindexService;

import static java.time.ZoneOffset.UTC;
import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@ResourceTest
class SearchIndexResourceTest {

	private static final String JOB_ID = "7d4c2b1a-3e5f-4a6b-8c7d-9e0f1a2b3c4d";
	private static final OffsetDateTime CREATED = OffsetDateTime.of(2026, 12, 18, 10, 15, 30, 123_000_000, UTC);
	private static final OffsetDateTime FINISHED = CREATED.plusMinutes(4);

	@Autowired
	private SearchReindexService searchReindexServiceMock;

	@Autowired
	private WebTestClient webTestClient;

	@Test
	void createReindexJob() {
		when(searchReindexServiceMock.start("joe01doe")).thenReturn(job("RUNNING", null));

		final var body = webTestClient.post()
			.uri("/search/reindex-jobs")
			.header(Identifier.HEADER_NAME, "joe01doe; type=adAccount")
			.exchange()
			.expectStatus().isAccepted()
			.expectHeader().location("/search/reindex-jobs/" + JOB_ID)
			.expectHeader().contentType(APPLICATION_JSON)
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		assertThatJson(body).isEqualTo("""
			{
			  "id": "%s",
			  "status": "RUNNING",
			  "created": "2026-12-18T10:15:30.123Z",
			  "createdBy": "joe01doe"
			}""".formatted(JOB_ID));
		verify(searchReindexServiceMock).start("joe01doe");
		verifyNoMoreInteractions(searchReindexServiceMock);
	}

	@Test
	void getReindexJobs() {
		when(searchReindexServiceMock.getJobs()).thenReturn(List.of(job("COMPLETED", FINISHED)));

		final var body = webTestClient.get()
			.uri("/search/reindex-jobs")
			.exchange()
			.expectStatus().isOk()
			.expectHeader().contentType(APPLICATION_JSON)
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		assertThatJson(body).isEqualTo("""
			[{
			  "id": "%s",
			  "status": "COMPLETED",
			  "created": "2026-12-18T10:15:30.123Z",
			  "createdBy": "joe01doe",
			  "finished": "2026-12-18T10:19:30.123Z"
			}]""".formatted(JOB_ID));
		verify(searchReindexServiceMock).getJobs();
		verifyNoMoreInteractions(searchReindexServiceMock);
	}

	@Test
	void getReindexJob() {
		when(searchReindexServiceMock.getJob(JOB_ID)).thenReturn(job("FAILED", FINISHED));

		final var job = webTestClient.get()
			.uri("/search/reindex-jobs/{jobId}", JOB_ID)
			.exchange()
			.expectStatus().isOk()
			.expectHeader().contentType(APPLICATION_JSON)
			.expectBody(ReindexJob.class)
			.returnResult()
			.getResponseBody();

		assertThat(job).isEqualTo(job("FAILED", FINISHED));
		verify(searchReindexServiceMock).getJob(JOB_ID);
		verifyNoMoreInteractions(searchReindexServiceMock);
	}

	private static ReindexJob job(final String status, final OffsetDateTime finished) {
		return ReindexJob.create()
			.withId(JOB_ID)
			.withStatus(status)
			.withCreated(CREATED)
			.withCreatedBy("joe01doe")
			.withFinished(finished);
	}
}
