package se.sundsvall.partyoverview.integration.legalentity;

import feign.Request;
import feign.RetryableException;
import generated.se.sundsvall.legalentity.OrganizationEngagement;
import generated.se.sundsvall.legalentity.OrganizationEngagementRelation;
import generated.se.sundsvall.legalentity.OrganizationEngagements;
import generated.se.sundsvall.legalentity.OrganizationIdentity;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.dept44.exception.ServerProblem;
import se.sundsvall.partyoverview.integration.IntegrationOutageException;
import se.sundsvall.partyoverview.integration.legalentity.model.Officer;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.apache.commons.lang3.exception.ExceptionUtils.getStackTrace;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.REQUEST_TIMEOUT;
import static org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static se.sundsvall.partyoverview.integration.legalentity.LegalEntityFixtures.SCA_ORGANIZATION_NUMBER;
import static se.sundsvall.partyoverview.integration.legalentity.LegalEntityFixtures.SCA_PARTY_ID;
import static se.sundsvall.partyoverview.integration.legalentity.LegalEntityFixtures.sca;

@ExtendWith(MockitoExtension.class)
class LegalEntityIntegrationTest {

	private static final String MUNICIPALITY_ID = "2281";

	@Mock
	private LegalEntityClient client;

	@InjectMocks
	private LegalEntityIntegration integration;

	@ParameterizedTest
	@ValueSource(strings = {
		SCA_PARTY_ID,
		"\"" + SCA_PARTY_ID + "\"",
		" \"442530DC-97C7-48AF-945F-E684A7211085\"\n"
	})
	void looksUpThePartyIdOfAnOrganizationNumber(final String answer) {
		when(client.getPartyId(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)).thenReturn(answer);

		assertThat(integration.getPartyId(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)).hasValue(SCA_PARTY_ID);
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"191212121212", "1212121212"
	})
	void looksUpASoleTradersNumberWithTenDigits(final String organizationNumber) {
		when(client.getPartyId(MUNICIPALITY_ID, "1212121212")).thenReturn(SCA_PARTY_ID);

		assertThat(integration.getPartyId(MUNICIPALITY_ID, organizationNumber)).hasValue(SCA_PARTY_ID);
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"5563793587", "556379358", "556379-3586", "191212121213"
	})
	@NullAndEmptySource
	void doesNotSendAnInvalidNumber(final String organizationNumber) {
		assertThat(integration.getPartyId(MUNICIPALITY_ID, organizationNumber)).isEmpty();
		assertThat(integration.getOfficers(MUNICIPALITY_ID, organizationNumber)).isEmpty();

		verifyNoInteractions(client);
	}

	@ParameterizedTest
	@ValueSource(ints = {
		400, 404
	})
	void givesNoPartyIdOn400And404(final int status) {
		when(client.getPartyId(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)).thenThrow(new ClientProblem(HttpStatus.valueOf(status), "No company " + SCA_ORGANIZATION_NUMBER));

		assertThat(integration.getPartyId(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		" \n"
	})
	@NullAndEmptySource
	void givesNoPartyIdWhenTheAnswerHasNoBody(final String answer) {
		when(client.getPartyId(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)).thenReturn(answer);

		assertThat(integration.getPartyId(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"not-a-uuid", "\"\"", "\"442530dc-97c7-48af-945f\""
	})
	void throwsAServerProblemWhenThePartyIdIsNoUuid(final String answer) {
		when(client.getPartyId(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)).thenReturn(answer);

		assertThatThrownBy(() -> integration.getPartyId(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER))
			.isInstanceOf(ServerProblem.class)
			.hasMessage("Bad Gateway: legalentity answered with a partyId that is not a UUID");
	}

	@Test
	void getsTheCompany() {
		when(client.getLegalEntity(MUNICIPALITY_ID, SCA_PARTY_ID.toUpperCase())).thenReturn(Optional.of(sca()));

		final var result = integration.getLegalEntity(MUNICIPALITY_ID, SCA_PARTY_ID.toUpperCase());

		assertThat(result).hasValueSatisfying(legalEntity -> {
			assertThat(legalEntity.partyId()).isEqualTo(SCA_PARTY_ID);
			assertThat(legalEntity.name()).isEqualTo("SCA Forest Products Aktiebolag");
			assertThat(legalEntity.organizationNumber()).isEqualTo(SCA_ORGANIZATION_NUMBER);
			assertThat(legalEntity.profile().workplaces()).hasSize(10);
		});
	}

	@Test
	void givesNoCompanyWhenLegalEntityHasNone() {
		when(client.getLegalEntity(MUNICIPALITY_ID, SCA_PARTY_ID)).thenReturn(Optional.empty());

		assertThat(integration.getLegalEntity(MUNICIPALITY_ID, SCA_PARTY_ID)).isEmpty();
	}

	@Test
	void givesNoCompanyOn404() {
		when(client.getLegalEntity(MUNICIPALITY_ID, SCA_PARTY_ID)).thenThrow(new ClientProblem(NOT_FOUND, "Not found"));

		assertThat(integration.getLegalEntity(MUNICIPALITY_ID, SCA_PARTY_ID)).isEmpty();
	}

	@Test
	void throwsA400FromGettingTheCompany() {
		when(client.getLegalEntity(MUNICIPALITY_ID, SCA_PARTY_ID)).thenThrow(new ClientProblem(BAD_REQUEST, "Bad id"));

		assertThatThrownBy(() -> integration.getLegalEntity(MUNICIPALITY_ID, SCA_PARTY_ID))
			.isInstanceOf(ClientProblem.class)
			.hasMessage("Bad Gateway: legalentity answered 400 Bad Request");
	}

	@Test
	void getsTheOfficersWithTheTenDigitNumber() {
		when(client.getEngagements(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)).thenReturn(Optional.of(new OrganizationEngagements().engagements(List.of(
			new OrganizationEngagement()
				.name("Tolvansson, Tolvan")
				.identity(new OrganizationIdentity().code("191212121212").type("PERSONAL_IDENTITY_NUMBER"))
				.relations(List.of(new OrganizationEngagementRelation().description("Styrelseledamot"), new OrganizationEngagementRelation().description("Verkställande direktör")))))));

		assertThat(integration.getOfficers(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER))
			.containsExactly(new Officer("Tolvansson, Tolvan", "Styrelseledamot, Verkställande direktör", "191212121212", "PERSONAL_IDENTITY_NUMBER"));
	}

	@Test
	void givesNoOfficersOn404OrWithoutAnAnswer() {
		when(client.getEngagements(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER))
			.thenThrow(new ClientProblem(NOT_FOUND, "Not found"))
			.thenReturn(Optional.empty());

		assertThat(integration.getOfficers(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)).isEmpty();
		assertThat(integration.getOfficers(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"191212121212", "1212121212"
	})
	void neverSendsASoleTradersNumberForOfficers(final String organizationNumber) {
		assertThat(integration.getOfficers(MUNICIPALITY_ID, organizationNumber)).isEmpty();

		verifyNoInteractions(client);
	}

	private static Stream<Arguments> calls() {
		return Stream.of(
			arguments("getPartyId", (Consumer<LegalEntityIntegration>) integration -> integration.getPartyId(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)),
			arguments("getLegalEntity", (Consumer<LegalEntityIntegration>) integration -> integration.getLegalEntity(MUNICIPALITY_ID, SCA_PARTY_ID)),
			arguments("getOfficers", (Consumer<LegalEntityIntegration>) integration -> integration.getOfficers(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("calls")
	void throwsA5xxAsAServerProblemWithoutTheDetail(final String name, final Consumer<LegalEntityIntegration> call) {
		failWith(new ServerProblem(INTERNAL_SERVER_ERROR, "legalentity error: {detail=Failed for " + SCA_ORGANIZATION_NUMBER + ", status=500}"));

		assertThatThrownBy(() -> call.accept(integration))
			.isInstanceOfSatisfying(ServerProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY))
			.hasMessage("Bad Gateway: legalentity answered 500 Internal Server Error")
			.satisfies(failure -> assertThat(getStackTrace(failure)).doesNotContain(SCA_ORGANIZATION_NUMBER, SCA_PARTY_ID));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("calls")
	void throwsAnother4xxAsAClientProblemWithoutTheDetail(final String name, final Consumer<LegalEntityIntegration> call) {
		for (final HttpStatus status : List.of(UNAUTHORIZED, CONFLICT)) {
			failWith(new ClientProblem(status, "Failed for " + SCA_ORGANIZATION_NUMBER));

			assertThatThrownBy(() -> call.accept(integration))
				.isInstanceOf(ClientProblem.class)
				.satisfies(failure -> assertThat(getStackTrace(failure)).doesNotContain(SCA_ORGANIZATION_NUMBER));
		}
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("calls")
	void throws408And429AsAnOutage(final String name, final Consumer<LegalEntityIntegration> call) {
		for (final HttpStatus status : List.of(REQUEST_TIMEOUT, TOO_MANY_REQUESTS)) {
			failWith(new ClientProblem(status, "Failed for " + SCA_ORGANIZATION_NUMBER));

			assertThatThrownBy(() -> call.accept(integration))
				.isInstanceOf(IntegrationOutageException.class)
				.satisfies(failure -> assertThat(getStackTrace(failure)).doesNotContain(SCA_ORGANIZATION_NUMBER));
		}
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("calls")
	void throwsATimeoutAsAnOutageWithoutTheUrl(final String name, final Consumer<LegalEntityIntegration> call) {
		final var request = Request.create(Request.HttpMethod.GET, "http://localhost/legalentity/2281/" + SCA_ORGANIZATION_NUMBER + "/guid", Map.of(), null, UTF_8, null);
		final var timeout = new SocketTimeoutException("Read timed out");
		failWith(new RetryableException(-1, "Read timed out executing GET " + request.url(), Request.HttpMethod.GET, timeout, (Long) null, request));

		assertThatThrownBy(() -> call.accept(integration))
			.isInstanceOf(IntegrationOutageException.class)
			.hasMessage("legalentity did not answer")
			.hasCause(timeout)
			.satisfies(failure -> assertThat(getStackTrace(failure)).doesNotContain(SCA_ORGANIZATION_NUMBER));
	}

	private void failWith(final RuntimeException failure) {
		lenient().doThrow(failure).when(client).getPartyId(anyString(), anyString());
		lenient().doThrow(failure).when(client).getLegalEntity(anyString(), anyString());
		lenient().doThrow(failure).when(client).getEngagements(anyString(), anyString());
	}
}
