package se.sundsvall.partyoverview.api;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.api.model.Address;
import se.sundsvall.partyoverview.api.model.ContactChannel;
import se.sundsvall.partyoverview.api.model.ContactPerson;
import se.sundsvall.partyoverview.api.model.Customer;
import se.sundsvall.partyoverview.api.model.CustomerLookup;
import se.sundsvall.partyoverview.service.CustomerLookupService;
import se.sundsvall.partyoverview.service.CustomerService;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@ResourceTest
class CustomerResourceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = "81471222-5798-11e9-ae24-57fa13b361e1";

	@Autowired
	private CustomerService customerServiceMock;

	@Autowired
	private CustomerLookupService customerLookupServiceMock;

	@Autowired
	private WebTestClient webTestClient;

	@AfterEach
	void verifyNoOtherCalls() {
		verifyNoMoreInteractions(customerServiceMock, customerLookupServiceMock);
	}

	@Test
	void getCustomer() {
		when(customerServiceMock.getCustomer(MUNICIPALITY_ID, PARTY_ID, List.of())).thenReturn(customer());

		final var response = webTestClient.get()
			.uri("/{municipalityId}/customers/{partyId}", MUNICIPALITY_ID, PARTY_ID)
			.exchange()
			.expectStatus().isOk()
			.expectHeader().contentType(APPLICATION_JSON)
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		// The values that are missing are left out, the empty lists are written
		assertThatJson(response).isEqualTo("""
			{
				"partyId": "81471222-5798-11e9-ae24-57fa13b361e1",
				"partyType": "PRIVATE",
				"protectionLevel": "SECRECY_MARKING",
				"classified": "J",
				"name": "Anna Andersson",
				"addresses": [{"type": "POSTAL_ADDRESS", "street": "Storgatan 1", "postalCode": "85230", "city": "Sundsvall"}],
				"contactChannels": [{"type": "PHONE", "value": "070-123 45 67"}],
				"contactPersons": [{"name": "Bo Berg", "contactChannels": [], "protectionLevel": "UNVERIFIED"}]
			}""");
		verify(customerServiceMock).getCustomer(MUNICIPALITY_ID, PARTY_ID, List.of());
	}

	@Test
	void getCustomerWithNamespaces() {
		when(customerServiceMock.getCustomer(MUNICIPALITY_ID, PARTY_ID, List.of("CONTACTCENTER", "BYGGR"))).thenReturn(customer());

		webTestClient.get()
			.uri(builder -> builder.path("/{municipalityId}/customers/{partyId}")
				.queryParam("namespace", "CONTACTCENTER", "BYGGR", "CONTACTCENTER")
				.build(MUNICIPALITY_ID, PARTY_ID))
			.exchange()
			.expectStatus().isOk();

		verify(customerServiceMock).getCustomer(MUNICIPALITY_ID, PARTY_ID, List.of("CONTACTCENTER", "BYGGR"));
	}

	@Test
	void getCustomerWithEmptyNamespaceIsWithoutFilter() {
		when(customerServiceMock.getCustomer(MUNICIPALITY_ID, PARTY_ID, List.of())).thenReturn(customer());

		webTestClient.get()
			.uri("/{municipalityId}/customers/{partyId}?namespace=", MUNICIPALITY_ID, PARTY_ID)
			.exchange()
			.expectStatus().isOk();

		verify(customerServiceMock).getCustomer(MUNICIPALITY_ID, PARTY_ID, List.of());
	}

	@Test
	void lookupCustomer() {
		final var lookup = CustomerLookup.create().withLegalId("5563793586").withPartyType("ENTERPRISE");
		when(customerLookupServiceMock.lookup(MUNICIPALITY_ID, lookup, List.of("CONTACTCENTER"))).thenReturn(customer());

		final var response = webTestClient.post()
			.uri(builder -> builder.path("/{municipalityId}/customers/lookup").queryParam("namespace", "CONTACTCENTER").build(MUNICIPALITY_ID))
			.contentType(APPLICATION_JSON)
			.bodyValue(lookup)
			.exchange()
			.expectStatus().isOk()
			.expectHeader().contentType(APPLICATION_JSON)
			.expectBody(Customer.class)
			.returnResult()
			.getResponseBody();

		assertThat(response).isEqualTo(customer());
		verify(customerLookupServiceMock).lookup(MUNICIPALITY_ID, lookup, List.of("CONTACTCENTER"));
	}

	@Test
	void deleteCustomer() {
		webTestClient.delete()
			.uri("/{municipalityId}/customers/{partyId}", MUNICIPALITY_ID, PARTY_ID)
			.header(Identifier.HEADER_NAME, "joe01doe; type=adAccount")
			.exchange()
			.expectStatus().isNoContent()
			.expectBody().isEmpty();

		final var caller = ArgumentCaptor.forClass(Identifier.class);
		verify(customerServiceMock).deleteCustomer(eq(MUNICIPALITY_ID), eq(PARTY_ID), caller.capture());
		assertThat(caller.getValue().getValue()).isEqualTo("joe01doe");
		assertThat(caller.getValue().getTypeString()).isEqualTo("adAccount");
	}

	@Test
	void deleteCustomerReturnsTheProblemFromTheService() {
		doThrow(Problem.notFound("The party is neither a customer nor a contact person at a customer in the municipality"))
			.when(customerServiceMock).deleteCustomer(eq(MUNICIPALITY_ID), eq(PARTY_ID), any());

		webTestClient.delete()
			.uri("/{municipalityId}/customers/{partyId}", MUNICIPALITY_ID, PARTY_ID)
			.header(Identifier.HEADER_NAME, "joe01doe; type=adAccount")
			.exchange()
			.expectStatus().isNotFound()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).isEqualTo("The party is neither a customer nor a contact person at a customer in the municipality"));

		verify(customerServiceMock).deleteCustomer(eq(MUNICIPALITY_ID), eq(PARTY_ID), any());
	}

	private static Customer customer() {
		return Customer.create()
			.withPartyId(PARTY_ID)
			.withPartyType("PRIVATE")
			.withProtectionLevel("SECRECY_MARKING")
			.withClassified("J")
			.withName("Anna Andersson")
			.withAddresses(List.of(Address.create().withType("POSTAL_ADDRESS").withStreet("Storgatan 1").withPostalCode("85230").withCity("Sundsvall")))
			.withContactChannels(List.of(ContactChannel.create().withType("PHONE").withValue("070-123 45 67")))
			.withContactPersons(List.of(ContactPerson.create().withName("Bo Berg").withContactChannels(List.of()).withProtectionLevel("UNVERIFIED")));
	}
}
