package se.sundsvall.partyoverview.api;

import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.api.model.TechnicalLogEntry;
import se.sundsvall.partyoverview.service.TechnicalLogService;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.data.domain.Sort.Order.asc;
import static org.springframework.data.domain.Sort.Order.desc;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@ResourceTest
class TechnicalLogResourceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = "81471222-5798-11e9-ae24-57fa13b361e1";
	private static final String SENT_BY = "joe01doe; type=adAccount";
	private static final String PARTY_LOG = "/{municipalityId}/customers/{partyId}/technical-log";
	private static final String MUNICIPALITY_LOG = "/{municipalityId}/technical-log";

	@Autowired
	private TechnicalLogService technicalLogServiceMock;

	@Autowired
	private WebTestClient webTestClient;

	@AfterEach
	void verifyNoOtherCalls() {
		verifyNoMoreInteractions(technicalLogServiceMock);
	}

	@Test
	void getPartyTechnicalLogIsSortedByCreatedDescendingByDefault() {
		final var pageable = PageRequest.of(0, 20, Sort.by(desc("created"), desc("id")));
		when(technicalLogServiceMock.getPartyLog(MUNICIPALITY_ID, PARTY_ID, pageable)).thenReturn(new PageImpl<>(List.of(TechnicalLogEntry.create()
			.withOutcome("CUSTOMER_DELETED")
			.withChannel("REST")
			.withRequestId("request-id")
			.withPerformedBy("joe01doe")
			.withCreated(OffsetDateTime.parse("2026-12-16T10:15:30.123+01:00"))), pageable, 1));

		final var response = webTestClient.get()
			.uri(PARTY_LOG, MUNICIPALITY_ID, PARTY_ID)
			.exchange()
			.expectStatus().isOk()
			.expectHeader().contentType(APPLICATION_JSON)
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		assertThatJson(response).isEqualTo("""
			{
				"content": [{
					"outcome": "CUSTOMER_DELETED",
					"channel": "REST",
					"requestId": "request-id",
					"performedBy": "joe01doe",
					"created": "2026-12-16T10:15:30.123+01:00"
				}],
				"page": {"size": 20, "number": 0, "totalElements": 1, "totalPages": 1}
			}""");
		verify(technicalLogServiceMock).getPartyLog(MUNICIPALITY_ID, PARTY_ID, pageable);
	}

	@Test
	void getPartyTechnicalLogWithPageAndSort() {
		final var pageable = PageRequest.of(1, 5, Sort.by(asc("created"), asc("id")));
		when(technicalLogServiceMock.getPartyLog(MUNICIPALITY_ID, PARTY_ID, pageable)).thenReturn(new PageImpl<>(List.of(), pageable, 5));

		webTestClient.get()
			.uri(PARTY_LOG + "?page=1&size=5&sort=created,asc", MUNICIPALITY_ID, PARTY_ID)
			.exchange()
			.expectStatus().isOk();

		verify(technicalLogServiceMock).getPartyLog(MUNICIPALITY_ID, PARTY_ID, pageable);
	}

	@Test
	void deletePartyTechnicalLog() {
		webTestClient.delete()
			.uri(PARTY_LOG, MUNICIPALITY_ID, PARTY_ID)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.exchange()
			.expectStatus().isNoContent()
			.expectBody().isEmpty();

		final var caller = ArgumentCaptor.forClass(Identifier.class);
		verify(technicalLogServiceMock).deletePartyLog(eq(MUNICIPALITY_ID), eq(PARTY_ID), isNull(), caller.capture());
		assertThat(caller.getValue().getValue()).isEqualTo("joe01doe");
	}

	/**
	 * The value is a URI variable, which the client encodes, so that a + in the offset is sent as %2B.
	 */
	@ParameterizedTest
	@CsvSource({
		"2021-01-01T00:00:00Z, 2021-01-01T00:00:00Z",
		"2021-01-01T00:00Z, 2021-01-01T00:00:00Z",
		"2021-06-01T12:30:00.123+02:00, 2021-06-01T12:30:00.123+02:00",
		"2021-01-01T00:00:00-05:00, 2021-01-01T00:00:00-05:00"
	})
	void deletePartyTechnicalLogCreatedBefore(final String createdBefore, final String expected) {
		webTestClient.delete()
			.uri(PARTY_LOG + "?createdBefore={createdBefore}", MUNICIPALITY_ID, PARTY_ID, createdBefore)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.exchange()
			.expectStatus().isNoContent();

		verify(technicalLogServiceMock).deletePartyLog(eq(MUNICIPALITY_ID), eq(PARTY_ID), eq(OffsetDateTime.parse(expected)), any());
	}

	@Test
	void deleteMunicipalityTechnicalLog() {
		webTestClient.delete()
			.uri(MUNICIPALITY_LOG + "?createdBefore=2021-01-01T00:00:00Z", MUNICIPALITY_ID)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.exchange()
			.expectStatus().isNoContent()
			.expectBody().isEmpty();

		final var caller = ArgumentCaptor.forClass(Identifier.class);
		verify(technicalLogServiceMock).deleteMunicipalityLog(eq(MUNICIPALITY_ID), eq(OffsetDateTime.parse("2021-01-01T00:00:00Z")), caller.capture());
		assertThat(caller.getValue().getValue()).isEqualTo("joe01doe");
	}

	@Test
	void deleteMunicipalityTechnicalLogReturnsTheProblemFromTheService() {
		doThrow(Problem.badRequest("createdBefore must not be in the future")).when(technicalLogServiceMock).deleteMunicipalityLog(eq(MUNICIPALITY_ID), any(), any());

		webTestClient.delete()
			.uri(MUNICIPALITY_LOG + "?createdBefore=2999-01-01T00:00:00Z", MUNICIPALITY_ID)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).isEqualTo("createdBefore must not be in the future"));

		verify(technicalLogServiceMock).deleteMunicipalityLog(eq(MUNICIPALITY_ID), eq(OffsetDateTime.parse("2999-01-01T00:00:00Z")), any());
	}
}
