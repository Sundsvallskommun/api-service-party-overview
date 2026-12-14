package se.sundsvall.partyoverview.service;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.dept44.exception.ServerProblem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.api.model.Customer;
import se.sundsvall.partyoverview.api.model.CustomerLookup;
import se.sundsvall.partyoverview.integration.IntegrationOutageException;
import se.sundsvall.partyoverview.integration.citizen.CitizenIntegration;
import se.sundsvall.partyoverview.integration.legalentity.LegalEntityIntegration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;

@ExtendWith({
	MockitoExtension.class, OutputCaptureExtension.class
})
class CustomerLookupServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PERSONAL_IDENTITY_NUMBER = "191212121212";
	private static final String ORGANIZATION_NUMBER = "5563793586";
	private static final String PARTY_ID = "81471222-5798-11e9-ae24-57fa13b361e1";
	private static final List<String> NAMESPACES = List.of("CONTACTCENTER");

	@Mock
	private CitizenIntegration citizenIntegrationMock;

	@Mock
	private LegalEntityIntegration legalEntityIntegrationMock;

	@Mock
	private CustomerService customerServiceMock;

	@InjectMocks
	private CustomerLookupService customerLookupService;

	@AfterEach
	void verifyNoOtherCalls() {
		verifyNoMoreInteractions(citizenIntegrationMock, legalEntityIntegrationMock, customerServiceMock);
	}

	@Test
	void lookupPrivate() {
		final var customer = Customer.create().withPartyId(PARTY_ID);
		when(citizenIntegrationMock.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_IDENTITY_NUMBER))).thenReturn(Map.of(PERSONAL_IDENTITY_NUMBER, PARTY_ID));
		when(customerServiceMock.getCustomer(MUNICIPALITY_ID, PARTY_ID, NAMESPACES)).thenReturn(customer);

		assertThat(customerLookupService.lookup(MUNICIPALITY_ID, lookup("PRIVATE", PERSONAL_IDENTITY_NUMBER), NAMESPACES)).isSameAs(customer);

		verifyNoInteractions(legalEntityIntegrationMock);
	}

	@Test
	void lookupEnterprise() {
		final var customer = Customer.create().withPartyId(PARTY_ID);
		when(legalEntityIntegrationMock.getPartyId(MUNICIPALITY_ID, ORGANIZATION_NUMBER)).thenReturn(Optional.of(PARTY_ID));
		when(customerServiceMock.getCustomer(MUNICIPALITY_ID, PARTY_ID, NAMESPACES)).thenReturn(customer);

		assertThat(customerLookupService.lookup(MUNICIPALITY_ID, lookup("ENTERPRISE", ORGANIZATION_NUMBER), NAMESPACES)).isSameAs(customer);

		verifyNoInteractions(citizenIntegrationMock);
	}

	@Test
	void lookupPrivateNumberNotFound() {
		when(citizenIntegrationMock.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_IDENTITY_NUMBER))).thenReturn(Map.of());

		assertThatThrownBy(() -> customerLookupService.lookup(MUNICIPALITY_ID, lookup("PRIVATE", PERSONAL_IDENTITY_NUMBER), NAMESPACES))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(NOT_FOUND);
				assertThat(problem.getDetail()).isEqualTo(CustomerService.CUSTOMER_NOT_FOUND).doesNotContain(PERSONAL_IDENTITY_NUMBER);
			});
	}

	@Test
	void lookupEnterpriseNumberNotFound() {
		when(legalEntityIntegrationMock.getPartyId(MUNICIPALITY_ID, ORGANIZATION_NUMBER)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> customerLookupService.lookup(MUNICIPALITY_ID, lookup("ENTERPRISE", ORGANIZATION_NUMBER), NAMESPACES))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(NOT_FOUND));
	}

	@ParameterizedTest
	@MethodSource("noAnswers")
	void lookupPrivateWithoutAnswer(final RuntimeException failure) {
		when(citizenIntegrationMock.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_IDENTITY_NUMBER))).thenThrow(failure);

		assertThatThrownBy(() -> customerLookupService.lookup(MUNICIPALITY_ID, lookup("PRIVATE", PERSONAL_IDENTITY_NUMBER), NAMESPACES))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(SERVICE_UNAVAILABLE);
				assertThat(problem.getDetail()).isEqualTo("Citizen did not answer, so the customer could not be looked up");
			});
	}

	@ParameterizedTest
	@MethodSource("noAnswers")
	void lookupEnterpriseWithoutAnswer(final RuntimeException failure) {
		when(legalEntityIntegrationMock.getPartyId(MUNICIPALITY_ID, ORGANIZATION_NUMBER)).thenThrow(failure);

		assertThatThrownBy(() -> customerLookupService.lookup(MUNICIPALITY_ID, lookup("ENTERPRISE", ORGANIZATION_NUMBER), NAMESPACES))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(SERVICE_UNAVAILABLE);
				assertThat(problem.getDetail()).isEqualTo("LegalEntity did not answer, so the customer could not be looked up");
			});
	}

	private static Stream<RuntimeException> noAnswers() {
		return Stream.of(
			new IntegrationOutageException("The integration did not answer"),
			new ServerProblem(BAD_GATEWAY, "Citizen answered 503 Service Unavailable"),
			CallNotPermittedException.createCallNotPermittedException(CircuitBreaker.ofDefaults("citizen")));
	}

	@Test
	void lookupPrivateRefused(final CapturedOutput output) {
		when(citizenIntegrationMock.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_IDENTITY_NUMBER))).thenThrow(new ClientProblem(BAD_GATEWAY, "Citizen answered 401 Unauthorized"));

		assertThatThrownBy(() -> customerLookupService.lookup(MUNICIPALITY_ID, lookup("PRIVATE", PERSONAL_IDENTITY_NUMBER), NAMESPACES))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY);
				assertThat(problem.getDetail()).isEqualTo("Citizen refused the call, so the customer could not be looked up");
			});
		assertThat(output.getAll()).contains("Citizen refused a customer lookup: Citizen answered 401 Unauthorized").doesNotContain(PERSONAL_IDENTITY_NUMBER);
	}

	@Test
	void lookupEnterpriseRefused(final CapturedOutput output) {
		when(legalEntityIntegrationMock.getPartyId(MUNICIPALITY_ID, ORGANIZATION_NUMBER)).thenThrow(new ClientProblem(BAD_GATEWAY, "LegalEntity answered 403 Forbidden"));

		assertThatThrownBy(() -> customerLookupService.lookup(MUNICIPALITY_ID, lookup("ENTERPRISE", ORGANIZATION_NUMBER), NAMESPACES))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY);
				assertThat(problem.getDetail()).isEqualTo("LegalEntity refused the call, so the customer could not be looked up");
			});
		assertThat(output.getAll()).contains("LegalEntity refused a customer lookup: LegalEntity answered 403 Forbidden").doesNotContain(ORGANIZATION_NUMBER);
	}

	@Test
	void lookupWithAnotherFailure() {
		final var failure = new IllegalStateException("A fault");
		when(citizenIntegrationMock.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_IDENTITY_NUMBER))).thenThrow(failure);

		assertThatThrownBy(() -> customerLookupService.lookup(MUNICIPALITY_ID, lookup("PRIVATE", PERSONAL_IDENTITY_NUMBER), NAMESPACES)).isSameAs(failure);
	}

	private static CustomerLookup lookup(final String partyType, final String legalId) {
		return CustomerLookup.create().withPartyType(partyType).withLegalId(legalId);
	}
}
