package se.sundsvall.partyoverview.api;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Order;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.partyoverview.api.model.Address;
import se.sundsvall.partyoverview.api.model.CustomerSearch;
import se.sundsvall.partyoverview.api.model.CustomerSearchHit;
import se.sundsvall.partyoverview.service.search.CustomerSearchService;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@ResourceTest
class CustomerSearchResourceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PATH = "/{municipalityId}/customers/search";

	@Autowired
	private CustomerSearchService customerSearchServiceMock;

	@Autowired
	private WebTestClient webTestClient;

	@AfterEach
	void verifyNoOtherCalls() {
		verifyNoMoreInteractions(customerSearchServiceMock);
	}

	@Test
	void searchCustomersByRelevanceByDefault() {
		final var search = CustomerSearch.create().withQuery("Anna Sundsvall");
		final var pageable = PageRequest.of(0, 20, Sort.by(Order.asc("id")));
		when(customerSearchServiceMock.search(MUNICIPALITY_ID, search, List.of(), pageable)).thenReturn(new PageImpl<>(List.of(hit()), pageable, 1));

		final var response = webTestClient.post()
			.uri(PATH, MUNICIPALITY_ID)
			.contentType(APPLICATION_JSON)
			.bodyValue("""
				{"query": "Anna Sundsvall"}""")
			.exchange()
			.expectStatus().isOk()
			.expectHeader().contentType(APPLICATION_JSON)
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		assertThatJson(response).isEqualTo("""
			{
				"content": [{
					"partyId": "81471222-5798-11e9-ae24-57fa13b361e1",
					"partyType": "PRIVATE",
					"protectionLevel": "SECRECY_MARKING",
					"classified": "J",
					"name": "Anna Andersson",
					"addresses": [{"type": "POSTAL_ADDRESS", "street": "Storgatan 1", "postalCode": "85230", "city": "Sundsvall"}],
					"hasProtectedContacts": true
				}],
				"page": {"size": 20, "number": 0, "totalElements": 1, "totalPages": 1}
			}""");
		verify(customerSearchServiceMock).search(MUNICIPALITY_ID, search, List.of(), pageable);
	}

	@Test
	void searchCustomersWithFiltersSortAndASizeAbove100() {
		final var search = CustomerSearch.create().withQuery("070-123 45 67").withPartyType("ENTERPRISE");
		final var pageable = PageRequest.of(2, 100, Sort.by(Order.desc("name"), Order.desc("id")));
		when(customerSearchServiceMock.search(MUNICIPALITY_ID, search, List.of("CONTACTCENTER", "BYGGR"), pageable)).thenReturn(new PageImpl<>(List.of(), pageable, 0));

		webTestClient.post()
			.uri(builder -> builder.path(PATH)
				.queryParam("namespace", "CONTACTCENTER", "BYGGR", "CONTACTCENTER")
				.queryParam("page", 2)
				.queryParam("size", 500)
				.queryParam("sort", "name,desc")
				.build(MUNICIPALITY_ID))
			.contentType(APPLICATION_JSON)
			.bodyValue("""
				{"query": "070-123 45 67", "partyType": "ENTERPRISE"}""")
			.exchange()
			.expectStatus().isOk();

		verify(customerSearchServiceMock).search(MUNICIPALITY_ID, search, List.of("CONTACTCENTER", "BYGGR"), pageable);
	}

	@Test
	void searchCustomersWithAnEmptyNamespaceIsWithoutFilter() {
		final var search = CustomerSearch.create().withQuery("Anna");
		final var pageable = PageRequest.of(0, 20, Sort.by(Order.asc("id")));
		when(customerSearchServiceMock.search(MUNICIPALITY_ID, search, List.of(), pageable)).thenReturn(new PageImpl<>(List.of(), pageable, 0));

		webTestClient.post()
			.uri(PATH + "?namespace=", MUNICIPALITY_ID)
			.contentType(APPLICATION_JSON)
			.bodyValue("""
				{"query": "Anna"}""")
			.exchange()
			.expectStatus().isOk();

		verify(customerSearchServiceMock).search(MUNICIPALITY_ID, search, List.of(), pageable);
	}

	private static CustomerSearchHit hit() {
		return CustomerSearchHit.create()
			.withPartyId("81471222-5798-11e9-ae24-57fa13b361e1")
			.withPartyType("PRIVATE")
			.withProtectionLevel("SECRECY_MARKING")
			.withClassified("J")
			.withName("Anna Andersson")
			.withAddresses(List.of(Address.create().withType("POSTAL_ADDRESS").withStreet("Storgatan 1").withPostalCode("85230").withCity("Sundsvall")))
			.withHasProtectedContacts(true);
	}
}
