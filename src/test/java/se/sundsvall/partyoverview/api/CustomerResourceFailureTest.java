package se.sundsvall.partyoverview.api;

import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.api.model.CustomerLookup;
import se.sundsvall.partyoverview.service.customer.CustomerLookupService;
import se.sundsvall.partyoverview.service.customer.CustomerService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;

@ResourceTest
@ExtendWith(OutputCaptureExtension.class)
class CustomerResourceFailureTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = "81471222-5798-11e9-ae24-57fa13b361e1";
	private static final String INVALID_NAMESPACE_MESSAGE = "not a valid namespace. Must be 2-32 characters and can only contain A-Z, a-z, 0-9, - and _";
	private static final String INVALID_LEGAL_ID_MESSAGE = "must be a personal identity number with 12 digits for PRIVATE, or for ENTERPRISE an organization number with 10 "
		+ "digits or a sole trader's personal identity number with 10 or 12 digits, written without a hyphen and with a right check digit";
	private static final String PERSONAL_IDENTITY_NUMBER = "191212121212";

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
	void getCustomerWithInvalidMunicipalityId() {
		final var problem = getCustomer("bad-municipality-id", PARTY_ID, "/{municipalityId}/customers/{partyId}");

		assertSingleViolation(problem, "municipalityId", "not a valid municipality ID");
	}

	@Test
	void getCustomerWithInvalidPartyId() {
		final var problem = getCustomer(MUNICIPALITY_ID, "not-a-uuid", "/{municipalityId}/customers/{partyId}");

		assertSingleViolation(problem, "partyId", "not a valid UUID");
	}

	@Test
	void getCustomerWithInvalidNamespace() {
		final var problem = getCustomer(MUNICIPALITY_ID, PARTY_ID, "/{municipalityId}/customers/{partyId}?namespace=CONTACT CENTER");

		assertSingleViolation(problem, "namespaces", INVALID_NAMESPACE_MESSAGE);
	}

	@Test
	void getCustomerWithMoreThanTenNamespaces() {
		final var query = IntStream.rangeClosed(1, 11).mapToObj(i -> "namespace=NS" + i).reduce((a, b) -> a + "&" + b).orElseThrow();

		final var problem = getCustomer(MUNICIPALITY_ID, PARTY_ID, "/{municipalityId}/customers/{partyId}?" + query);

		assertSingleViolation(problem, "namespaces", "size must be between 0 and 10");
	}

	@ParameterizedTest
	@MethodSource("invalidLookups")
	void lookupWithInvalidBody(final String body, final String expectedField, final String expectedMessage, final CapturedOutput output) {
		final var problem = webTestClient.post()
			.uri("/{municipalityId}/customers/lookup", MUNICIPALITY_ID)
			.contentType(APPLICATION_JSON)
			.bodyValue(body)
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		assertThat(problem).contains(expectedField, expectedMessage).doesNotContain(PERSONAL_IDENTITY_NUMBER, "19121212-1212");
		assertThat(output.getAll()).doesNotContain(PERSONAL_IDENTITY_NUMBER, "19121212-1212");
	}

	private static Stream<Arguments> invalidLookups() {
		return Stream.of(
			arguments("""
				{"partyType": "PRIVATE"}""", "legalId", "must not be blank"),
			arguments("""
				{"legalId": "191212121212"}""", "partyType", "must not be null"),
			arguments("""
				{"legalId": "191212121212", "partyType": "COMPANY"}""", "partyType", "must be one of: [PRIVATE, ENTERPRISE]"),
			arguments("""
				{"legalId": "19121212-1212", "partyType": "PRIVATE"}""", "legalId", INVALID_LEGAL_ID_MESSAGE));
	}

	@Test
	void lookupWithoutBody() {
		webTestClient.post()
			.uri("/{municipalityId}/customers/lookup", MUNICIPALITY_ID)
			.contentType(APPLICATION_JSON)
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON);
	}

	@Test
	void lookupWithInvalidMunicipalityIdAndNamespace() {
		final var problem = webTestClient.post()
			.uri("/{municipalityId}/customers/lookup?namespace=A", "bad-municipality-id")
			.contentType(APPLICATION_JSON)
			.bodyValue(CustomerLookup.create().withLegalId(PERSONAL_IDENTITY_NUMBER).withPartyType("PRIVATE"))
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertThat(problem).isNotNull();
		assertThat(problem.getViolations()).extracting(violation -> violation.message())
			.containsExactlyInAnyOrder("not a valid municipality ID", INVALID_NAMESPACE_MESSAGE);
	}

	@Test
	void deleteCustomerWithoutSentBy() {
		webTestClient.delete()
			.uri("/{municipalityId}/customers/{partyId}", MUNICIPALITY_ID, PARTY_ID)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).contains(Identifier.HEADER_NAME));
	}

	@ParameterizedTest
	@MethodSource("invalidSentBy")
	void deleteCustomerWithInvalidSentBy(final String sentBy, final String expectedDetail) {
		webTestClient.delete()
			.uri("/{municipalityId}/customers/{partyId}", MUNICIPALITY_ID, PARTY_ID)
			.header(Identifier.HEADER_NAME, sentBy)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(Problem.class)
			.value(problem -> assertThat(problem.getDetail()).startsWith(expectedDetail));
	}

	private static Stream<Arguments> invalidSentBy() {
		return Stream.of(
			arguments("joe01doe", "X-Sent-By is missing or cannot be parsed"),
			arguments("a".repeat(256) + "; type=adAccount", "X-Sent-By is longer than 255 characters"));
	}

	@ParameterizedTest
	@MethodSource("invalidDeletePaths")
	void deleteCustomerWithInvalidPath(final String municipalityId, final String partyId, final String expectedField, final String expectedMessage) {
		final var problem = webTestClient.delete()
			.uri("/{municipalityId}/customers/{partyId}", municipalityId, partyId)
			.header(Identifier.HEADER_NAME, "joe01doe; type=adAccount")
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertSingleViolation(problem, expectedField, expectedMessage);
	}

	private static Stream<Arguments> invalidDeletePaths() {
		return Stream.of(
			arguments("bad-municipality-id", PARTY_ID, "municipalityId", "not a valid municipality ID"),
			arguments(MUNICIPALITY_ID, "not-a-uuid", "partyId", "not a valid UUID"));
	}

	private ConstraintViolationProblem getCustomer(final String municipalityId, final String partyId, final String uri) {
		return webTestClient.get()
			.uri(uri, municipalityId, partyId)
			.exchange()
			.expectStatus().isBadRequest()
			.expectHeader().contentType(APPLICATION_PROBLEM_JSON)
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();
	}

	private static void assertSingleViolation(final ConstraintViolationProblem problem, final String expectedField, final String expectedMessage) {
		assertThat(problem).isNotNull();
		assertThat(problem.getStatus()).isEqualTo(BAD_REQUEST);
		assertThat(problem.getViolations()).singleElement().satisfies(violation -> {
			assertThat(violation.field()).contains(expectedField);
			assertThat(violation.message()).isEqualTo(expectedMessage);
		});
	}
}
