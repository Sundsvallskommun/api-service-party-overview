package se.sundsvall.partyoverview.api;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.api.model.PartyRole;
import se.sundsvall.partyoverview.api.model.SourcePartyRoles;
import se.sundsvall.partyoverview.service.party.PartyRoleService;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@ResourceTest
class PartyRoleResourceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String SOURCE = "CASE_DATA";
	private static final String SENT_BY = "joe01doe; type=adAccount";

	@Autowired
	private PartyRoleService partyRoleServiceMock;

	@Autowired
	private WebTestClient webTestClient;

	@Test
	void getPartyRoles() {
		when(partyRoleServiceMock.getPartyRoles(MUNICIPALITY_ID)).thenReturn(List.of(
			SourcePartyRoles.create().withSource(SOURCE).withRoles(List.of(
				PartyRole.create().withRole("").withClassification("UNCLASSIFIED"),
				PartyRole.create().withNamespace("CONTACTCENTER").withRole("APPLICANT").withClassification("CUSTOMER")))));

		final var response = webTestClient.get()
			.uri("/{municipalityId}/party-roles", MUNICIPALITY_ID)
			.exchange()
			.expectStatus().isOk()
			.expectHeader().contentType(APPLICATION_JSON)
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		// The empty role is written, and a missing namespace is left out
		assertThatJson(response).isEqualTo("""
			[{
				"source": "CASE_DATA",
				"roles": [
					{"role": "", "classification": "UNCLASSIFIED"},
					{"namespace": "CONTACTCENTER", "role": "APPLICANT", "classification": "CUSTOMER"}
				]
			}]""");
		verify(partyRoleServiceMock).getPartyRoles(MUNICIPALITY_ID);
		verifyNoMoreInteractions(partyRoleServiceMock);
	}

	@Test
	void getSourcePartyRoles() {
		when(partyRoleServiceMock.getPartyRoles(MUNICIPALITY_ID, SOURCE)).thenReturn(List.of(
			PartyRole.create().withRole("").withClassification("UNCLASSIFIED"),
			PartyRole.create().withNamespace("CONTACTCENTER").withRole("APPLICANT").withClassification("CUSTOMER")));

		final var response = webTestClient.get()
			.uri("/{municipalityId}/party-roles/{source}", MUNICIPALITY_ID, SOURCE)
			.exchange()
			.expectStatus().isOk()
			.expectHeader().contentType(APPLICATION_JSON)
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		// The form of the body to PUT
		assertThatJson(response).isEqualTo("""
			[
				{"role": "", "classification": "UNCLASSIFIED"},
				{"namespace": "CONTACTCENTER", "role": "APPLICANT", "classification": "CUSTOMER"}
			]""");
		verify(partyRoleServiceMock).getPartyRoles(MUNICIPALITY_ID, SOURCE);
		verifyNoMoreInteractions(partyRoleServiceMock);
	}

	@Test
	void replacePartyRoles() {
		final var partyRoles = List.of(
			PartyRole.create().withRole("").withClassification("IGNORED"),
			PartyRole.create().withRole("   ").withNamespace("NS").withClassification("CONTACT_PERSON"),
			PartyRole.create().withRole("A".repeat(64)).withNamespace("CONTACTCENTER").withClassification("CUSTOMER"));

		replace(partyRoles);

		verify(partyRoleServiceMock).replacePartyRoles(MUNICIPALITY_ID, SOURCE, partyRoles, "joe01doe");
		verifyNoMoreInteractions(partyRoleServiceMock);
	}

	@Test
	void replacePartyRolesWithEmptyList() {
		replace(List.of());

		verify(partyRoleServiceMock).replacePartyRoles(MUNICIPALITY_ID, SOURCE, List.of(), "joe01doe");
		verifyNoMoreInteractions(partyRoleServiceMock);
	}

	private void replace(final List<PartyRole> partyRoles) {
		webTestClient.put()
			.uri("/{municipalityId}/party-roles/{source}", MUNICIPALITY_ID, SOURCE)
			.header(Identifier.HEADER_NAME, SENT_BY)
			.contentType(APPLICATION_JSON)
			.bodyValue(partyRoles)
			.exchange()
			.expectStatus().isNoContent()
			.expectBody().isEmpty();
	}
}
