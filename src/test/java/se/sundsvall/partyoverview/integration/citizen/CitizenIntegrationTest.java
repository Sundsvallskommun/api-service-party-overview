package se.sundsvall.partyoverview.integration.citizen;

import feign.Request;
import feign.RetryableException;
import generated.se.sundsvall.citizen.CitizenExtended;
import generated.se.sundsvall.citizen.PersonGuidBatch;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.dept44.exception.ServerProblem;
import se.sundsvall.partyoverview.integration.IntegrationOutageException;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.apache.commons.lang3.exception.ExceptionUtils.getStackTrace;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.REQUEST_TIMEOUT;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;

@ExtendWith(MockitoExtension.class)
class CitizenIntegrationTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PERSONAL_IDENTITY_NUMBER = "191212121212";
	private static final String OTHER_PERSONAL_IDENTITY_NUMBER = "198112189876";
	private static final UUID PARTY_ID = UUID.fromString("8a6a3ef6-e0b0-4e46-b4c0-3a5b1f7c6a10");
	private static final UUID OTHER_PARTY_ID = UUID.fromString("0b9d5a52-34a5-4e3c-8e1d-5c4b2a1f0e9d");

	@Mock
	private CitizenClient client;

	@InjectMocks
	private CitizenIntegration integration;

	@Test
	void looksUpThePartyIdsOfValidNumbers() {
		when(client.getPersonIds(MUNICIPALITY_ID, List.of(PERSONAL_IDENTITY_NUMBER, OTHER_PERSONAL_IDENTITY_NUMBER)))
			.thenReturn(List.of(
				new PersonGuidBatch().personNumber(PERSONAL_IDENTITY_NUMBER).personId(PARTY_ID).success(true),
				new PersonGuidBatch().personNumber(OTHER_PERSONAL_IDENTITY_NUMBER).personId(OTHER_PARTY_ID).success(true)));

		final var result = integration.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_IDENTITY_NUMBER, "191212121213", "5563793586", "1212121212", PERSONAL_IDENTITY_NUMBER,
			OTHER_PERSONAL_IDENTITY_NUMBER));

		assertThat(result).containsExactly(Map.entry(PERSONAL_IDENTITY_NUMBER, PARTY_ID.toString()), Map.entry(OTHER_PERSONAL_IDENTITY_NUMBER, OTHER_PARTY_ID.toString()));
	}

	@Test
	void mapsOnlyTheElementsWithSuccess() {
		final var answer = new ArrayList<PersonGuidBatch>();
		answer.add(null);
		answer.add(new PersonGuidBatch().personNumber(PERSONAL_IDENTITY_NUMBER).personId(PARTY_ID).success(false).errorMessage("Not found"));
		answer.add(new PersonGuidBatch().personNumber(OTHER_PERSONAL_IDENTITY_NUMBER).personId(OTHER_PARTY_ID));
		when(client.getPersonIds(eq(MUNICIPALITY_ID), any())).thenReturn(answer);

		assertThat(integration.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_IDENTITY_NUMBER, OTHER_PERSONAL_IDENTITY_NUMBER))).isEmpty();
	}

	@Test
	void ignoresElementsWithoutPersonIdOrNumberOrForANumberThatWasNotAskedFor() {
		when(client.getPersonIds(eq(MUNICIPALITY_ID), any())).thenReturn(List.of(
			new PersonGuidBatch().personNumber(PERSONAL_IDENTITY_NUMBER).success(true),
			new PersonGuidBatch().personId(OTHER_PARTY_ID).success(true),
			new PersonGuidBatch().personNumber(OTHER_PERSONAL_IDENTITY_NUMBER).personId(OTHER_PARTY_ID).success(true),
			new PersonGuidBatch().personNumber(PERSONAL_IDENTITY_NUMBER).personId(PARTY_ID).success(true),
			new PersonGuidBatch().personNumber(PERSONAL_IDENTITY_NUMBER).personId(OTHER_PARTY_ID).success(true)));

		assertThat(integration.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_IDENTITY_NUMBER))).containsExactly(Map.entry(PERSONAL_IDENTITY_NUMBER, PARTY_ID.toString()));
	}

	@Test
	void doesNotCallCitizenWithoutAValidNumber() {
		assertThat(integration.getPartyIds(MUNICIPALITY_ID, List.of("191212121213", "1212121212"))).isEmpty();
		assertThat(integration.getPartyIds(MUNICIPALITY_ID, List.of())).isEmpty();

		verifyNoInteractions(client);
	}

	@Test
	void givesNoPartyIdsWhenTheAnswerIsEmpty() {
		when(client.getPersonIds(eq(MUNICIPALITY_ID), any())).thenReturn(null);

		assertThat(integration.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_IDENTITY_NUMBER))).isEmpty();
	}

	@Test
	void getsAPersonByTheirPartyIdInLowerCase() {
		when(client.getCitizen(MUNICIPALITY_ID, PARTY_ID.toString().toUpperCase()))
			.thenReturn(Optional.of(new CitizenExtended().personId(PARTY_ID).givenname("Test").lastname("Testsson").classified("J")));

		final var result = integration.getCitizen(MUNICIPALITY_ID, PARTY_ID.toString().toUpperCase());

		assertThat(result).hasValueSatisfying(citizen -> {
			assertThat(citizen.partyId()).isEqualTo(PARTY_ID.toString());
			assertThat(citizen.protectionLevel()).isEqualTo(SECRECY_MARKING);
			assertThat(citizen.name()).isEqualTo("Test Testsson");
		});
	}

	@Test
	void givesNoPersonWhenCitizenHasNone() {
		when(client.getCitizen(MUNICIPALITY_ID, PARTY_ID.toString())).thenReturn(Optional.empty());

		assertThat(integration.getCitizen(MUNICIPALITY_ID, PARTY_ID.toString())).isEmpty();
	}

	@Test
	void givesNoPersonOn404() {
		when(client.getCitizen(MUNICIPALITY_ID, PARTY_ID.toString())).thenThrow(new ClientProblem(NOT_FOUND, "No person " + PARTY_ID));

		assertThat(integration.getCitizen(MUNICIPALITY_ID, PARTY_ID.toString())).isEmpty();
	}

	@Test
	void getsPersonsByTheirPartyIdInLowerCase() {
		final var other = new CitizenExtended().personId(OTHER_PARTY_ID).givenname("Other");
		final var notAskedFor = new CitizenExtended().personId(UUID.randomUUID()).givenname("Not asked for");
		when(client.getCitizens(MUNICIPALITY_ID, List.of(PARTY_ID.toString(), OTHER_PARTY_ID.toString())))
			.thenReturn(List.of(new CitizenExtended().personId(PARTY_ID).givenname("Test"), other, notAskedFor, new CitizenExtended().personId(PARTY_ID).givenname("Twice")));

		final var result = integration.getCitizens(MUNICIPALITY_ID, List.of(PARTY_ID.toString().toUpperCase(), OTHER_PARTY_ID.toString(), PARTY_ID.toString()));

		assertThat(result).containsOnlyKeys(PARTY_ID.toString(), OTHER_PARTY_ID.toString());
		assertThat(result.get(PARTY_ID.toString()).name()).isEqualTo("Test");
		assertThat(result.get(OTHER_PARTY_ID.toString()).name()).isEqualTo("Other");
	}

	@Test
	void leavesOutAPersonThatIsMissingFromTheBatch() {
		when(client.getCitizens(MUNICIPALITY_ID, List.of(PARTY_ID.toString(), OTHER_PARTY_ID.toString())))
			.thenReturn(List.of(new CitizenExtended().personId(OTHER_PARTY_ID)));

		assertThat(integration.getCitizens(MUNICIPALITY_ID, List.of(PARTY_ID.toString(), OTHER_PARTY_ID.toString()))).containsOnlyKeys(OTHER_PARTY_ID.toString());
	}

	@Test
	void doesNotCallCitizenWithoutPartyIds() {
		assertThat(integration.getCitizens(MUNICIPALITY_ID, List.of())).isEmpty();

		verifyNoInteractions(client);
	}

	@Test
	void givesNoPersonsWhenTheAnswerIsEmpty() {
		when(client.getCitizens(eq(MUNICIPALITY_ID), any())).thenReturn(null);

		assertThat(integration.getCitizens(MUNICIPALITY_ID, List.of(PARTY_ID.toString()))).isEmpty();
	}

	private static Stream<Arguments> calls() {
		return Stream.of(
			arguments("getPartyIds", (Consumer<CitizenIntegration>) integration -> integration.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_IDENTITY_NUMBER))),
			arguments("getCitizen", (Consumer<CitizenIntegration>) integration -> integration.getCitizen(MUNICIPALITY_ID, PARTY_ID.toString())),
			arguments("getCitizens", (Consumer<CitizenIntegration>) integration -> integration.getCitizens(MUNICIPALITY_ID, List.of(PARTY_ID.toString()))));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("calls")
	void says401MeansThatThePermissionInMetakatalogenIsMissing(final String name, final Consumer<CitizenIntegration> call) {
		failWith(new ClientProblem(UNAUTHORIZED, "Unauthorized for " + PERSONAL_IDENTITY_NUMBER));

		assertThatThrownBy(() -> call.accept(integration))
			.isInstanceOfSatisfying(ClientProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY);
				assertThat(problem.getDetail()).contains("401", "Metakatalogen");
			});
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("calls")
	void throwsA5xxAsAServerProblem(final String name, final Consumer<CitizenIntegration> call) {
		failWith(new ServerProblem(SERVICE_UNAVAILABLE, "Failed for " + PERSONAL_IDENTITY_NUMBER));

		assertThatThrownBy(() -> call.accept(integration))
			.isInstanceOf(ServerProblem.class)
			.hasMessage("Bad Gateway: citizen answered 503 Service Unavailable")
			.satisfies(failure -> assertThat(getStackTrace(failure)).doesNotContain(PERSONAL_IDENTITY_NUMBER, PARTY_ID.toString()));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("calls")
	void throwsAnother4xxAsAClientProblem(final String name, final Consumer<CitizenIntegration> call) {
		failWith(new ClientProblem(BAD_REQUEST, "Bad number " + PERSONAL_IDENTITY_NUMBER));

		assertThatThrownBy(() -> call.accept(integration))
			.isInstanceOf(ClientProblem.class)
			.hasMessage("Bad Gateway: citizen answered 400 Bad Request");
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("calls")
	void throws408And429AsAnOutage(final String name, final Consumer<CitizenIntegration> call) {
		for (final HttpStatus status : List.of(REQUEST_TIMEOUT, TOO_MANY_REQUESTS)) {
			failWith(new ClientProblem(status, "Slow down"));

			assertThatThrownBy(() -> call.accept(integration)).isInstanceOf(IntegrationOutageException.class);
		}
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("calls")
	void throwsATimeoutAsAnOutageWithoutTheUrl(final String name, final Consumer<CitizenIntegration> call) {
		final var request = Request.create(Request.HttpMethod.GET, "http://localhost/citizen/2281/" + PARTY_ID, Map.of(), null, UTF_8, null);
		final var timeout = new SocketTimeoutException("Read timed out");
		failWith(new RetryableException(-1, "Read timed out executing GET " + request.url(), Request.HttpMethod.GET, timeout, (Long) null, request));

		assertThatThrownBy(() -> call.accept(integration))
			.isInstanceOf(IntegrationOutageException.class)
			.hasCause(timeout)
			.satisfies(failure -> assertThat(getStackTrace(failure)).doesNotContain(PARTY_ID.toString()));
	}

	private void failWith(final RuntimeException failure) {
		lenient().doThrow(failure).when(client).getPersonIds(anyString(), any());
		lenient().doThrow(failure).when(client).getCitizen(anyString(), anyString());
		lenient().doThrow(failure).when(client).getCitizens(anyString(), any());
	}
}
