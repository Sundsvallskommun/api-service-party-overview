package se.sundsvall.partyoverview.api;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.api.model.HistoryEntry;
import se.sundsvall.partyoverview.api.model.Note;
import se.sundsvall.partyoverview.api.model.Participant;
import se.sundsvall.partyoverview.api.model.PerformedBy;
import se.sundsvall.partyoverview.service.NoteService;
import se.sundsvall.partyoverview.service.model.IfMatch;
import tools.jackson.databind.JsonNode;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.data.domain.Sort.Order.asc;
import static org.springframework.data.domain.Sort.Order.desc;
import static org.springframework.http.HttpHeaders.ETAG;
import static org.springframework.http.HttpHeaders.IF_MATCH;
import static org.springframework.http.HttpHeaders.LOCATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@ResourceTest
class NoteResourceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = "81471222-5798-11e9-ae24-57fa13b361e1";
	private static final String NOTE_ID = "3c1d6a0e-5b8f-4f0a-9d2e-6f7a8b9c0d1e";
	private static final String SENT_BY = "joe01doe; type=adAccount";
	private static final String MERGE_PATCH_JSON = "application/merge-patch+json";
	private static final OffsetDateTime CREATED = OffsetDateTime.parse("2026-11-02T10:15:30+01:00");
	private static final String NOTE_JSON = """
		{
			"id": "%s",
			"namespace": "CONTACTCENTER",
			"subject": "Samtal",
			"body": "Kunden ringde.",
			"participants": [{"type": "partyId", "value": "%s"}],
			"version": 3,
			"created": "2026-11-02T10:15:30+01:00",
			"createdBy": "joe01doe",
			"modified": "2026-11-03T10:15:30+01:00",
			"modifiedBy": "ann02doe"
		}""".formatted(NOTE_ID, PARTY_ID);

	@Autowired
	private NoteService noteServiceMock;

	@Autowired
	private WebTestClient webTestClient;

	@AfterEach
	void verifyNoOtherCalls() {
		verifyNoMoreInteractions(noteServiceMock);
	}

	@Test
	void getNotes() {
		final var pageable = PageRequest.of(0, 20, Sort.by(desc("created"), desc("id")));
		when(noteServiceMock.getNotes(MUNICIPALITY_ID, PARTY_ID, List.of(), pageable)).thenReturn(new PageImpl<>(List.of(note()), pageable, 1));

		final var response = webTestClient.get()
			.uri("/{municipalityId}/customers/{partyId}/notes", MUNICIPALITY_ID, PARTY_ID)
			.exchange()
			.expectStatus().isOk()
			.expectHeader().contentType(APPLICATION_JSON)
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		assertThatJson(response).isEqualTo("""
			{
				"content": [%s],
				"page": {"size": 20, "number": 0, "totalElements": 1, "totalPages": 1}
			}""".formatted(NOTE_JSON));
		verify(noteServiceMock).getNotes(MUNICIPALITY_ID, PARTY_ID, List.of(), pageable);
	}

	@Test
	void getNotesWithNamespacesAndSort() {
		final var pageable = PageRequest.of(1, 5, Sort.by(asc("modified"), asc("id")));
		when(noteServiceMock.getNotes(MUNICIPALITY_ID, PARTY_ID, List.of("A1", "B1"), pageable)).thenReturn(new PageImpl<>(List.of(), pageable, 5));

		webTestClient.get()
			.uri("/{municipalityId}/customers/{partyId}/notes?namespace=A1&namespace=B1&namespace=A1&page=1&size=5&sort=modified,asc", MUNICIPALITY_ID, PARTY_ID)
			.exchange()
			.expectStatus().isOk();

		verify(noteServiceMock).getNotes(MUNICIPALITY_ID, PARTY_ID, List.of("A1", "B1"), pageable);
	}

	@Test
	void createNote() {
		final var created = note();
		when(noteServiceMock.createNote(eq(MUNICIPALITY_ID), eq(PARTY_ID), any(), any())).thenReturn(created);

		final var response = webTestClient.post()
			.uri("/{municipalityId}/customers/{partyId}/notes", MUNICIPALITY_ID, PARTY_ID)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.contentType(APPLICATION_JSON)
			.bodyValue("""
				{
					"namespace": "CONTACTCENTER",
					"subject": "Samtal",
					"body": "Kunden ringde.",
					"participants": [{"type": "partyId", "value": " 81471222-5798-11E9-AE24-57FA13B361E1 "}],
					"id": "ignored",
					"version": 7
				}""")
			.exchange()
			.expectStatus().isCreated()
			.expectHeader().valueEquals(LOCATION, "/2281/customers/%s/notes/%s".formatted(PARTY_ID, NOTE_ID))
			.expectHeader().valueEquals(ETAG, "\"3\"")
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		assertThatJson(response).isEqualTo(NOTE_JSON);
		final var note = ArgumentCaptor.forClass(Note.class);
		final var caller = ArgumentCaptor.forClass(Identifier.class);
		verify(noteServiceMock).createNote(eq(MUNICIPALITY_ID), eq(PARTY_ID), note.capture(), caller.capture());
		assertThat(note.getValue().getNamespace()).isEqualTo("CONTACTCENTER");
		assertThat(note.getValue().getParticipants()).containsExactly(Participant.create().withType("partyId").withValue(" 81471222-5798-11E9-AE24-57FA13B361E1 "));
		assertThat(caller.getValue().getValue()).isEqualTo("joe01doe");
		assertThat(caller.getValue().getType()).isEqualTo(Identifier.Type.AD_ACCOUNT);
	}

	@Test
	void createNoteWithOnlyBody() {
		when(noteServiceMock.createNote(eq(MUNICIPALITY_ID), eq(PARTY_ID), any(), any())).thenReturn(note());

		webTestClient.post()
			.uri("/{municipalityId}/customers/{partyId}/notes", MUNICIPALITY_ID, PARTY_ID)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.contentType(APPLICATION_JSON)
			.bodyValue("""
				{"body": "%s", "subject": "%s", "participants": %s}""".formatted("b".repeat(10_000), "s".repeat(255), participants(50)))
			.exchange()
			.expectStatus().isCreated();

		verify(noteServiceMock).createNote(eq(MUNICIPALITY_ID), eq(PARTY_ID), any(), any());
	}

	@Test
	void getNote() {
		when(noteServiceMock.getNote(MUNICIPALITY_ID, PARTY_ID, NOTE_ID)).thenReturn(note());

		final var response = webTestClient.get()
			.uri("/{municipalityId}/customers/{partyId}/notes/{noteId}", MUNICIPALITY_ID, PARTY_ID, NOTE_ID)
			.exchange()
			.expectStatus().isOk()
			.expectHeader().valueEquals(ETAG, "\"3\"")
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		assertThatJson(response).isEqualTo(NOTE_JSON);
		verify(noteServiceMock).getNote(MUNICIPALITY_ID, PARTY_ID, NOTE_ID);
	}

	@Test
	void getGlobalNoteWithoutNamespace() {
		when(noteServiceMock.getNote(MUNICIPALITY_ID, PARTY_ID, NOTE_ID)).thenReturn(Note.create().withId(NOTE_ID).withBody("b").withParticipants(List.of()).withVersion(0L));

		final var response = webTestClient.get()
			.uri("/{municipalityId}/customers/{partyId}/notes/{noteId}", MUNICIPALITY_ID, PARTY_ID, NOTE_ID)
			.exchange()
			.expectStatus().isOk()
			.expectHeader().valueEquals(ETAG, "\"0\"")
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		assertThatJson(response).isEqualTo("""
			{"id": "%s", "body": "b", "participants": [], "version": 0}""".formatted(NOTE_ID));
		verify(noteServiceMock).getNote(MUNICIPALITY_ID, PARTY_ID, NOTE_ID);
	}

	@Test
	void updateNote() {
		when(noteServiceMock.updateNote(eq(MUNICIPALITY_ID), eq(PARTY_ID), eq(NOTE_ID), any(), any(), any())).thenReturn(note().withVersion(4L));

		webTestClient.patch()
			.uri("/{municipalityId}/customers/{partyId}/notes/{noteId}", MUNICIPALITY_ID, PARTY_ID, NOTE_ID)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.header(IF_MATCH, "W/\"3\", \"x\", \"5\"")
			.header("Content-Type", MERGE_PATCH_JSON)
			.bodyValue("""
				{"subject": null, "participants": []}""")
			.exchange()
			.expectStatus().isOk()
			.expectHeader().valueEquals(ETAG, "\"4\"");

		final var patch = ArgumentCaptor.forClass(JsonNode.class);
		final var ifMatch = ArgumentCaptor.forClass(IfMatch.class);
		final var caller = ArgumentCaptor.forClass(Identifier.class);
		verify(noteServiceMock).updateNote(eq(MUNICIPALITY_ID), eq(PARTY_ID), eq(NOTE_ID), patch.capture(), ifMatch.capture(), caller.capture());
		assertThatJson(patch.getValue().toString()).isEqualTo("""
			{"subject": null, "participants": []}""");
		assertThat(ifMatch.getValue().tags()).isEqualTo(Set.of("3", "x", "5"));
		assertThat(caller.getValue().getValue()).isEqualTo("joe01doe");
	}

	@Test
	void deleteNote() {
		webTestClient.delete()
			.uri("/{municipalityId}/customers/{partyId}/notes/{noteId}", MUNICIPALITY_ID, PARTY_ID, NOTE_ID)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.header(IF_MATCH, "\"3\"")
			.exchange()
			.expectStatus().isNoContent()
			.expectBody().isEmpty();

		final var caller = ArgumentCaptor.forClass(Identifier.class);
		verify(noteServiceMock).deleteNote(eq(MUNICIPALITY_ID), eq(PARTY_ID), eq(NOTE_ID), eq(new IfMatch(Set.of("3"))), caller.capture());
		assertThat(caller.getValue().getValue()).isEqualTo("joe01doe");
	}

	@Test
	void getHistory() {
		final var pageable = PageRequest.of(0, 20, Sort.by(desc("occurred"), desc("id")));
		when(noteServiceMock.getHistory(MUNICIPALITY_ID, PARTY_ID, NOTE_ID, pageable)).thenReturn(new PageImpl<>(List.of(HistoryEntry.create()
			.withType("UPDATED")
			.withPerformedBy(PerformedBy.create().withType("AD_ACCOUNT").withValue("joe01doe"))
			.withOccurred(CREATED)), pageable, 1));

		final var response = webTestClient.get()
			.uri("/{municipalityId}/customers/{partyId}/notes/{noteId}/history", MUNICIPALITY_ID, PARTY_ID, NOTE_ID)
			.exchange()
			.expectStatus().isOk()
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		assertThatJson(response).isEqualTo("""
			{
				"content": [{"type": "UPDATED", "performedBy": {"type": "AD_ACCOUNT", "value": "joe01doe"}, "occurred": "2026-11-02T10:15:30+01:00"}],
				"page": {"size": 20, "number": 0, "totalElements": 1, "totalPages": 1}
			}""");
		verify(noteServiceMock).getHistory(MUNICIPALITY_ID, PARTY_ID, NOTE_ID, pageable);
	}

	@Test
	void getHistoryWithSort() {
		final Pageable pageable = PageRequest.of(0, 20, Sort.by(asc("occurred"), asc("id")));
		when(noteServiceMock.getHistory(MUNICIPALITY_ID, PARTY_ID, NOTE_ID, pageable)).thenReturn(new PageImpl<>(List.of(), pageable, 0));

		webTestClient.get()
			.uri("/{municipalityId}/customers/{partyId}/notes/{noteId}/history?sort=occurred,asc", MUNICIPALITY_ID, PARTY_ID, NOTE_ID)
			.exchange()
			.expectStatus().isOk();

		verify(noteServiceMock).getHistory(MUNICIPALITY_ID, PARTY_ID, NOTE_ID, pageable);
	}

	static String participants(final int count) {
		final var values = new StringBuilder("[");
		for (var i = 0; i < count; i++) {
			values.append(i == 0 ? "" : ",").append("""
				{"type": "custom", "value": "p%d"}""".formatted(i));
		}
		return values.append(']').toString();
	}

	private static Note note() {
		return Note.create()
			.withId(NOTE_ID)
			.withNamespace("CONTACTCENTER")
			.withSubject("Samtal")
			.withBody("Kunden ringde.")
			.withParticipants(List.of(Participant.create().withType("partyId").withValue(PARTY_ID)))
			.withVersion(3L)
			.withCreated(CREATED)
			.withCreatedBy("joe01doe")
			.withModified(CREATED.plusDays(1))
			.withModifiedBy("ann02doe");
	}
}
