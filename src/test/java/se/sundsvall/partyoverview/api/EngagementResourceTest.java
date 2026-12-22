package se.sundsvall.partyoverview.api;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Order;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.partyoverview.api.model.ContactChannel;
import se.sundsvall.partyoverview.api.model.Engagement;
import se.sundsvall.partyoverview.api.model.HistoryEntry;
import se.sundsvall.partyoverview.api.model.PerformedBy;
import se.sundsvall.partyoverview.service.engagement.EngagementService;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static se.sundsvall.partyoverview.integration.db.model.ObjectType.CONTRACT;

@ResourceTest
class EngagementResourceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = "81471222-5798-11e9-ae24-57fa13b361e1";
	private static final String ENGAGEMENT_ID = "0d64beb2-3aa9-4a7c-8d5f-a5e1d1b3a6f1";
	private static final OffsetDateTime SOURCE_MODIFIED = OffsetDateTime.of(2026, 11, 3, 8, 0, 0, 0, ZoneOffset.ofHours(1));

	@Autowired
	private EngagementService engagementServiceMock;

	@Autowired
	private WebTestClient webTestClient;

	@AfterEach
	void verifyNoOtherCalls() {
		verifyNoMoreInteractions(engagementServiceMock);
	}

	@Test
	void getEngagementsSortedBySourceModifiedByDefault() {
		final var pageable = PageRequest.of(0, 20, Sort.by(Order.desc("sourceModified"), Order.desc("id")));
		when(engagementServiceMock.getEngagements(MUNICIPALITY_ID, PARTY_ID, List.of(), null, pageable)).thenReturn(new PageImpl<>(List.of(engagement()), pageable, 1));

		final var response = webTestClient.get()
			.uri("/{municipalityId}/customers/{partyId}/engagements", MUNICIPALITY_ID, PARTY_ID)
			.exchange()
			.expectStatus().isOk()
			.expectHeader().contentType(APPLICATION_JSON)
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		assertThatJson(response).inPath("content").isEqualTo("""
			[{
				"id": "0d64beb2-3aa9-4a7c-8d5f-a5e1d1b3a6f1",
				"objectType": "ERRAND",
				"source": "SUPPORT_MANAGEMENT",
				"objectId": "f0882f1d-06bc-47fd-b017-1d8307f5ce95",
				"roles": ["APPLICANT"],
				"sourceModified": "2026-11-03T08:00:00+01:00",
				"contactChannels": [{"type": "EMAIL", "value": "anna@example.com"}],
				"contactPersons": []
			}]""");
		assertThatJson(response).isObject().containsOnlyKeys("content", "page");
		assertThatJson(response).inPath("page").isEqualTo("""
			{"size": 20, "number": 0, "totalElements": 1, "totalPages": 1}""");
		verify(engagementServiceMock).getEngagements(MUNICIPALITY_ID, PARTY_ID, List.of(), null, pageable);
	}

	@Test
	void getEngagementsWithFiltersAndSort() {
		final var pageable = PageRequest.of(1, 100, Sort.by(Order.asc("sourceCreated"), Order.asc("id")));
		when(engagementServiceMock.getEngagements(MUNICIPALITY_ID, PARTY_ID, List.of("CONTACTCENTER", "BYGGR"), CONTRACT, pageable)).thenReturn(new PageImpl<>(List.of(), pageable, 0));

		webTestClient.get()
			.uri(builder -> builder.path("/{municipalityId}/customers/{partyId}/engagements")
				.queryParam("namespace", "CONTACTCENTER", "BYGGR")
				.queryParam("objectType", "CONTRACT")
				.queryParam("page", 1)
				.queryParam("size", 101)
				.queryParam("sort", "sourceCreated,asc")
				.build(MUNICIPALITY_ID, PARTY_ID))
			.exchange()
			.expectStatus().isOk();

		verify(engagementServiceMock).getEngagements(MUNICIPALITY_ID, PARTY_ID, List.of("CONTACTCENTER", "BYGGR"), CONTRACT, pageable);
	}

	@Test
	void getEngagementsWithEmptyFiltersIsWithoutFilter() {
		final var pageable = PageRequest.of(0, 20, Sort.by(Order.desc("sourceModified"), Order.desc("id")));
		when(engagementServiceMock.getEngagements(MUNICIPALITY_ID, PARTY_ID, List.of(), null, pageable)).thenReturn(new PageImpl<>(List.of(), pageable, 0));

		webTestClient.get()
			.uri("/{municipalityId}/customers/{partyId}/engagements?namespace=&objectType=", MUNICIPALITY_ID, PARTY_ID)
			.exchange()
			.expectStatus().isOk();

		verify(engagementServiceMock).getEngagements(MUNICIPALITY_ID, PARTY_ID, List.of(), null, pageable);
	}

	@Test
	void getEngagement() {
		when(engagementServiceMock.getEngagement(MUNICIPALITY_ID, PARTY_ID, ENGAGEMENT_ID)).thenReturn(engagement());

		final var response = webTestClient.get()
			.uri("/{municipalityId}/customers/{partyId}/engagements/{engagementId}", MUNICIPALITY_ID, PARTY_ID, ENGAGEMENT_ID)
			.exchange()
			.expectStatus().isOk()
			.expectHeader().contentType(APPLICATION_JSON)
			.expectBody(Engagement.class)
			.returnResult()
			.getResponseBody();

		assertThat(response).usingRecursiveComparison().ignoringFields("sourceModified").isEqualTo(engagement());
		assertThat(response.getSourceModified()).isAtSameInstantAs(SOURCE_MODIFIED);
		verify(engagementServiceMock).getEngagement(MUNICIPALITY_ID, PARTY_ID, ENGAGEMENT_ID);
	}

	@Test
	void getHistorySortedByOccurredByDefault() {
		final var pageable = PageRequest.of(0, 20, Sort.by(Order.desc("occurred"), Order.desc("id")));
		final var entry = HistoryEntry.create()
			.withType("STATUS_CHANGED")
			.withDescription("Ärendet har avslutats")
			.withPerformedBy(PerformedBy.create().withType("adAccount").withValue("joe01doe"))
			.withOccurred(SOURCE_MODIFIED);
		when(engagementServiceMock.getHistory(MUNICIPALITY_ID, PARTY_ID, ENGAGEMENT_ID, pageable)).thenReturn(new PageImpl<>(List.of(entry), pageable, 1));

		final var response = webTestClient.get()
			.uri("/{municipalityId}/customers/{partyId}/engagements/{engagementId}/history", MUNICIPALITY_ID, PARTY_ID, ENGAGEMENT_ID)
			.exchange()
			.expectStatus().isOk()
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		assertThatJson(response).inPath("content").isEqualTo("""
			[{
				"type": "STATUS_CHANGED",
				"description": "Ärendet har avslutats",
				"performedBy": {"type": "adAccount", "value": "joe01doe"},
				"occurred": "2026-11-03T08:00:00+01:00"
			}]""");
		verify(engagementServiceMock).getHistory(MUNICIPALITY_ID, PARTY_ID, ENGAGEMENT_ID, pageable);
	}

	private static Engagement engagement() {
		return Engagement.create()
			.withId(ENGAGEMENT_ID)
			.withObjectType("ERRAND")
			.withSource("SUPPORT_MANAGEMENT")
			.withObjectId("f0882f1d-06bc-47fd-b017-1d8307f5ce95")
			.withRoles(List.of("APPLICANT"))
			.withSourceModified(SOURCE_MODIFIED)
			.withContactChannels(List.of(ContactChannel.create().withType("EMAIL").withValue("anna@example.com")))
			.withContactPersons(List.of());
	}
}
