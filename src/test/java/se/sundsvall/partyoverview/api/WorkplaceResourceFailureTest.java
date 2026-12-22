package se.sundsvall.partyoverview.api;

import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;
import se.sundsvall.partyoverview.service.customer.CustomerService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;

@ResourceTest
class WorkplaceResourceFailureTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = "442530dc-97c7-48af-945f-e684a7211085";
	private static final String WORKPLACES = "/{municipalityId}/customers/{partyId}/workplaces";

	@Autowired
	private CustomerService customerServiceMock;

	@Autowired
	private WebTestClient webTestClient;

	@AfterEach
	void verifyNoOtherCalls() {
		verifyNoMoreInteractions(customerServiceMock);
	}

	@ParameterizedTest(name = "{2}")
	@MethodSource("invalidPaths")
	void invalidPath(final String municipalityId, final String partyId, final String expectedField, final String expectedMessage) {
		final var problem = webTestClient.get()
			.uri(WORKPLACES, municipalityId, partyId)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertThat(problem).isNotNull();
		assertThat(problem.getViolations()).singleElement().satisfies(violation -> {
			assertThat(violation.field()).contains(expectedField);
			assertThat(violation.message()).isEqualTo(expectedMessage);
		});
	}

	private static Stream<Arguments> invalidPaths() {
		return Stream.of(
			arguments("bad-municipality-id", PARTY_ID, "municipalityId", "not a valid municipality ID"),
			arguments(MUNICIPALITY_ID, "not-a-uuid", "partyId", "not a valid UUID"));
	}

	@Test
	void sortIsNotAllowed() {
		webTestClient.get()
			.uri(WORKPLACES + "?sort=name", MUNICIPALITY_ID, PARTY_ID)
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).isEqualTo("The list has a fixed order and cannot be sorted"));
	}

}
