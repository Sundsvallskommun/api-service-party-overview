package se.sundsvall.partyoverview.service;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.dept44.exception.ServerProblem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.integration.IntegrationOutageException;
import se.sundsvall.partyoverview.integration.citizen.CitizenIntegration;
import se.sundsvall.partyoverview.integration.citizen.model.Citizen;
import se.sundsvall.partyoverview.integration.legalentity.LegalEntityIntegration;
import se.sundsvall.partyoverview.service.model.ResolvedParty.EnterpriseParty;
import se.sundsvall.partyoverview.service.model.ResolvedParty.PrivateParty;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.ENTERPRISE;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.legalentity.LegalEntityFixtures.SCA_PARTY_ID;
import static se.sundsvall.partyoverview.integration.legalentity.LegalEntityFixtures.scaLegalEntity;

@ExtendWith({
	MockitoExtension.class, OutputCaptureExtension.class
})
class PartyResolverTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = "8a6a3ef6-e0b0-4e46-b4c0-3a5b1f7c6a10";

	@Mock
	private CitizenIntegration citizenIntegration;

	@Mock
	private LegalEntityIntegration legalEntityIntegration;

	@InjectMocks
	private PartyResolver resolver;

	@Test
	void givesPrivateForAPersonThatCitizenKnows() {
		final var citizen = new Citizen(PARTY_ID, NONE, "N", "N", "Test Testsson", List.of());
		when(citizenIntegration.getCitizen(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(citizen));

		final var result = resolver.resolve(MUNICIPALITY_ID, PARTY_ID);

		assertThat(result).containsInstanceOf(PrivateParty.class).hasValueSatisfying(party -> assertThat(party.partyType()).isEqualTo(PRIVATE));
		assertThat(((PrivateParty) result.orElseThrow()).citizen()).isSameAs(citizen);
		verifyNoInteractions(legalEntityIntegration);
	}

	@Test
	void givesEnterpriseForACompanyThatOnlyLegalEntityKnows() {
		final var legalEntity = scaLegalEntity();
		when(citizenIntegration.getCitizen(MUNICIPALITY_ID, SCA_PARTY_ID)).thenReturn(Optional.empty());
		when(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, SCA_PARTY_ID)).thenReturn(Optional.of(legalEntity));

		final var result = resolver.resolve(MUNICIPALITY_ID, SCA_PARTY_ID);

		assertThat(result).containsInstanceOf(EnterpriseParty.class).hasValueSatisfying(party -> assertThat(party.partyType()).isEqualTo(ENTERPRISE));
		assertThat(((EnterpriseParty) result.orElseThrow()).legalEntity()).isSameAs(legalEntity);
	}

	@Test
	void givesNothingForAPartyIdThatNobodyKnows() {
		when(citizenIntegration.getCitizen(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.empty());
		when(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.empty());

		assertThat(resolver.resolve(MUNICIPALITY_ID, PARTY_ID)).isEmpty();
	}

	@Test
	void gives503WithoutAskingLegalEntityWhenCitizenDoesNotAnswer() {
		when(citizenIntegration.getCitizen(MUNICIPALITY_ID, PARTY_ID)).thenThrow(new ServerProblem(BAD_GATEWAY, "Citizen answered 500 Internal Server Error"));

		assertThatThrownBy(() -> resolver.resolve(MUNICIPALITY_ID, PARTY_ID))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(SERVICE_UNAVAILABLE);
				assertThat(problem.getDetail()).isEqualTo("Citizen did not answer, so the party type could not be decided");
			});
		verifyNoInteractions(legalEntityIntegration);
	}

	@Test
	void gives503WhenLegalEntityDoesNotAnswer() {
		when(citizenIntegration.getCitizen(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.empty());
		when(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, PARTY_ID)).thenThrow(new IntegrationOutageException("LegalEntity did not answer"));

		assertThatThrownBy(() -> resolver.resolve(MUNICIPALITY_ID, PARTY_ID))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(SERVICE_UNAVAILABLE);
				assertThat(problem.getDetail()).isEqualTo("LegalEntity did not answer, so the party type could not be decided");
			});
	}

	@Test
	void gives503WhenTheCircuitBreakerIsOpen() {
		when(citizenIntegration.getCitizen(MUNICIPALITY_ID, PARTY_ID)).thenThrow(CallNotPermittedException.createCallNotPermittedException(CircuitBreaker.ofDefaults("citizen")));

		assertThatThrownBy(() -> resolver.resolve(MUNICIPALITY_ID, PARTY_ID))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(SERVICE_UNAVAILABLE));
	}

	@Test
	void gives502AndLogsTheReasonWhenLegalEntityRefusesTheCall(final CapturedOutput output) {
		when(citizenIntegration.getCitizen(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.empty());
		when(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, PARTY_ID)).thenThrow(new ClientProblem(BAD_GATEWAY, "LegalEntity answered 403 Forbidden"));

		assertThatThrownBy(() -> resolver.resolve(MUNICIPALITY_ID, PARTY_ID))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY);
				assertThat(problem.getDetail()).isEqualTo("LegalEntity refused the call, so the party type could not be decided");
			});
		assertThat(output.getAll()).contains("LegalEntity refused a call that decides a party type: LegalEntity answered 403 Forbidden").doesNotContain(PARTY_ID);
	}

	@Test
	void throwsAnotherFailureAsItIs() {
		final var failure = new IllegalStateException("unexpected");
		when(citizenIntegration.getCitizen(MUNICIPALITY_ID, PARTY_ID)).thenThrow(failure);

		assertThatThrownBy(() -> resolver.resolve(MUNICIPALITY_ID, PARTY_ID)).isSameAs(failure);
	}
}
