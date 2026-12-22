package se.sundsvall.partyoverview.api;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.partyoverview.api.model.NamedCode;
import se.sundsvall.partyoverview.api.model.SniCode;
import se.sundsvall.partyoverview.api.model.Workplace;
import se.sundsvall.partyoverview.service.customer.CustomerService;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@ResourceTest
class WorkplaceResourceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = "442530dc-97c7-48af-945f-e684a7211085";

	@Autowired
	private CustomerService customerServiceMock;

	@Autowired
	private WebTestClient webTestClient;

	@AfterEach
	void verifyNoOtherCalls() {
		verifyNoMoreInteractions(customerServiceMock);
	}

	@Test
	void getWorkplaces() {
		final var pageable = PageRequest.of(0, 20);
		final var workplace = Workplace.create()
			.withCfarNumber("47331574")
			.withName("SCA-HÄLSAN")
			.withAddresses(List.of())
			.withEmployeeSize(NamedCode.create().withCode("3").withName("5-9 anställda"))
			.withSniCodes(List.of(SniCode.create().withCode("86212").withName("Företagshälsovård")));
		when(customerServiceMock.getWorkplaces(MUNICIPALITY_ID, PARTY_ID, pageable)).thenReturn(new PageImpl<>(List.of(workplace), pageable, 1));

		final var response = webTestClient.get()
			.uri("/{municipalityId}/customers/{partyId}/workplaces", MUNICIPALITY_ID, PARTY_ID)
			.exchange()
			.expectStatus().isOk()
			.expectHeader().contentType(APPLICATION_JSON)
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		assertThatJson(response).inPath("content").isEqualTo("""
			[{
				"cfarNumber": "47331574",
				"name": "SCA-HÄLSAN",
				"mainWorkplace": false,
				"addresses": [],
				"employeeSize": {"code": "3", "name": "5-9 anställda"},
				"sniCodes": [{"code": "86212", "name": "Företagshälsovård"}]
			}]""");
		verify(customerServiceMock).getWorkplaces(MUNICIPALITY_ID, PARTY_ID, pageable);
	}
}
