package se.sundsvall.partyoverview.integration;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.http.Fault;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.net.ProtocolException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.wiremock.spring.EnableWireMock;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.dept44.exception.ServerProblem;
import se.sundsvall.dept44.rabbitmq.TransientFailures;
import se.sundsvall.partyoverview.Application;
import se.sundsvall.partyoverview.integration.citizen.CitizenIntegration;
import se.sundsvall.partyoverview.integration.exception.IntegrationOutageException;
import se.sundsvall.partyoverview.integration.legalentity.LegalEntityIntegration;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.apache.commons.lang3.exception.ExceptionUtils.getStackTrace;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;
import static se.sundsvall.partyoverview.integration.legalentity.LegalEntityFixtures.SCA_ORGANIZATION_NUMBER;
import static se.sundsvall.partyoverview.integration.legalentity.LegalEntityFixtures.SCA_PARTY_ID;
import static se.sundsvall.partyoverview.integration.legalentity.LegalEntityFixtures.scaJson;

/**
 * The Feign clients for Citizen and LegalEntity against WireMock: OAuth2, the error decoder, the timeouts, the circuit
 * breakers and the payload log.
 */
@ActiveProfiles("junit")
@SpringBootTest(classes = Application.class, webEnvironment = RANDOM_PORT, properties = {
	"integration.citizen.read-timeout=PT0.5S",
	"integration.legalentity.read-timeout=PT0.5S"
})
@AutoConfigureWebTestClient
@EnableWireMock
class IntegrationClientsTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PERSONAL_IDENTITY_NUMBER = "191212121212";
	private static final String PARTY_ID = "8a6a3ef6-e0b0-4e46-b4c0-3a5b1f7c6a10";
	private static final String CITIZEN = "/citizen/" + MUNICIPALITY_ID;
	private static final String LEGAL_ENTITY = "/legalentity/" + MUNICIPALITY_ID;
	private static final String PAYLOAD_LOGGER = "se.sundsvall.dept44.payload";

	@Autowired
	private CitizenIntegration citizenIntegration;

	@Autowired
	private LegalEntityIntegration legalEntityIntegration;

	@Autowired
	private CircuitBreakerRegistry circuitBreakerRegistry;

	@Autowired
	private TransientFailures transientFailures;

	@Autowired
	private WebTestClient webTestClient;

	private final ListAppender<ILoggingEvent> payloadLog = new ListAppender<>();

	@BeforeEach
	void setUp() {
		circuitBreakerRegistry.circuitBreaker("citizen").reset();
		circuitBreakerRegistry.circuitBreaker("legalentity").reset();
		stubFor(post(urlPathEqualTo("/api-gateway/token"))
			.willReturn(okJson("{\"access_token\":\"the-token\",\"token_type\":\"Bearer\",\"expires_in\":3600}")));
		payloadLog.start();
		((Logger) LoggerFactory.getLogger(PAYLOAD_LOGGER)).addAppender(payloadLog);
	}

	@AfterEach
	void tearDown() {
		((Logger) LoggerFactory.getLogger(PAYLOAD_LOGGER)).detachAppender(payloadLog);
	}

	@Test
	void callsCitizenWithShowClassifiedEveryTimeAndNeverWithAPersonalIdentityNumberInTheUrl() {
		stubCitizen();

		assertThat(citizenIntegration.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_IDENTITY_NUMBER))).containsEntry(PERSONAL_IDENTITY_NUMBER, PARTY_ID);
		assertThat(citizenIntegration.getCitizen(MUNICIPALITY_ID, PARTY_ID)).hasValueSatisfying(citizen -> {
			assertThat(citizen.name()).isEqualTo("Test Testsson");
			assertThat(citizen.addresses()).singleElement().satisfies(address -> assertThat(address.getStreet()).isEqualTo("STORGATAN 1"));
		});
		assertThat(citizenIntegration.getCitizens(MUNICIPALITY_ID, List.of(PARTY_ID))).containsOnlyKeys(PARTY_ID);

		verify(postRequestedFor(urlPathEqualTo(CITIZEN + "/guid/batch"))
			.withQueryParam("ShowClassified", equalTo("true"))
			.withHeader("Authorization", equalTo("Bearer the-token"))
			.withRequestBody(equalToJson("[\"%s\"]".formatted(PERSONAL_IDENTITY_NUMBER))));
		verify(getRequestedFor(urlPathEqualTo(CITIZEN + "/" + PARTY_ID)).withQueryParam("ShowClassified", equalTo("true")));
		verify(postRequestedFor(urlPathEqualTo(CITIZEN + "/batch")).withQueryParam("ShowClassified", equalTo("true")));
		assertThat(WireMock.findAll(anyRequestedFor(anyUrl()))).allSatisfy(request -> assertThat(request.getUrl()).doesNotContain(PERSONAL_IDENTITY_NUMBER));
	}

	@Test
	void givesNoPersonWhenCitizenAnswers204Or404() {
		stubFor(get(urlPathEqualTo(CITIZEN + "/" + PARTY_ID)).willReturn(aResponse().withStatus(204)));
		assertThat(citizenIntegration.getCitizen(MUNICIPALITY_ID, PARTY_ID)).isEmpty();

		stubFor(get(urlPathEqualTo(CITIZEN + "/" + PARTY_ID)).willReturn(problem(404)));
		assertThat(citizenIntegration.getCitizen(MUNICIPALITY_ID, PARTY_ID)).isEmpty();
	}

	@Test
	void says401FromCitizenMeansThatThePermissionInMetakatalogenIsMissing() {
		stubFor(post(urlPathEqualTo(CITIZEN + "/batch")).willReturn(problem(401)));

		assertThatThrownBy(() -> citizenIntegration.getCitizens(MUNICIPALITY_ID, List.of(PARTY_ID)))
			.isInstanceOfSatisfying(ClientProblem.class, problem -> assertThat(problem.getDetail()).contains("Metakatalogen"));
	}

	@Test
	void sendsShowClassifiedOnceAlsoWhenTheCallIsRetriedWithANewToken() {
		stubFor(get(urlPathEqualTo(CITIZEN + "/" + PARTY_ID)).willReturn(invalidToken()));

		assertThatThrownBy(() -> citizenIntegration.getCitizen(MUNICIPALITY_ID, PARTY_ID))
			.isInstanceOfSatisfying(ClientProblem.class, problem -> assertThat(problem.getDetail()).contains("Metakatalogen"));

		assertThat(WireMock.findAll(getRequestedFor(urlPathEqualTo(CITIZEN + "/" + PARTY_ID)))).hasSize(2)
			.allSatisfy(request -> assertThat(request.queryParameter("ShowClassified").values()).containsExactly("true"));
	}

	@Test
	void readsLegalEntitysAnswers() {
		stubLegalEntity();

		assertThat(legalEntityIntegration.getPartyId(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)).hasValue(SCA_PARTY_ID);
		assertThat(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, SCA_PARTY_ID)).hasValueSatisfying(legalEntity -> {
			assertThat(legalEntity.name()).isEqualTo("SCA Forest Products Aktiebolag");
			assertThat(legalEntity.profile().workplaces()).hasSize(10);
		});
		assertThat(legalEntityIntegration.getOfficers(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)).singleElement()
			.satisfies(officer -> assertThat(officer.function()).isEqualTo("Styrelseledamot, Verkställande direktör"));
	}

	@Test
	void givesNothingWhenLegalEntityAnswers204Or404Or400() {
		stubFor(get(urlPathMatching(LEGAL_ENTITY + "/.*")).willReturn(problem(404)));

		assertThat(legalEntityIntegration.getPartyId(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)).isEmpty();
		assertThat(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, SCA_PARTY_ID)).isEmpty();
		assertThat(legalEntityIntegration.getOfficers(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)).isEmpty();

		stubFor(get(urlPathEqualTo(LEGAL_ENTITY + "/" + SCA_ORGANIZATION_NUMBER + "/guid")).willReturn(problem(400)));

		assertThat(legalEntityIntegration.getPartyId(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)).isEmpty();

		stubFor(get(urlPathEqualTo(LEGAL_ENTITY + "/" + SCA_ORGANIZATION_NUMBER + "/guid")).willReturn(aResponse().withStatus(204)));

		assertThat(legalEntityIntegration.getPartyId(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)).isEmpty();
	}

	@Test
	void doesNotOpenTheCircuitBreakerOnASeriesOf400() {
		stubFor(get(urlPathMatching(LEGAL_ENTITY + "/.*")).willReturn(problem(400)));
		stubFor(post(urlPathMatching(CITIZEN + "/.*")).willReturn(problem(400)));

		for (var i = 0; i < 2 * minimumNumberOfCalls("legalentity"); i++) {
			assertThat(legalEntityIntegration.getPartyId(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER)).isEmpty();
			assertThatThrownBy(() -> legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, SCA_PARTY_ID)).isInstanceOf(ClientProblem.class);
			assertThatThrownBy(() -> citizenIntegration.getCitizens(MUNICIPALITY_ID, List.of(PARTY_ID))).isInstanceOf(ClientProblem.class);
		}

		assertThat(circuitBreakerRegistry.circuitBreaker("legalentity").getState()).isEqualTo(CircuitBreaker.State.CLOSED);
		assertThat(circuitBreakerRegistry.circuitBreaker("citizen").getState()).isEqualTo(CircuitBreaker.State.CLOSED);
	}

	@Test
	void opensTheCircuitBreakerOnASeriesOf5xxWithoutTheDetailInTheException() {
		stubFor(get(urlPathMatching(LEGAL_ENTITY + "/.*")).willReturn(problem(503)));
		stubFor(post(urlPathMatching(CITIZEN + "/.*")).willReturn(problem(500)));

		for (var i = 0; i < minimumNumberOfCalls("legalentity"); i++) {
			assertThatThrownBy(() -> legalEntityIntegration.getPartyId(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER))
				.isInstanceOf(ServerProblem.class)
				.satisfies(failure -> assertThat(getStackTrace(failure)).doesNotContain(SCA_ORGANIZATION_NUMBER, PERSONAL_IDENTITY_NUMBER));
		}
		for (var i = 0; i < minimumNumberOfCalls("citizen"); i++) {
			assertThatThrownBy(() -> citizenIntegration.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_IDENTITY_NUMBER)))
				.isInstanceOf(ServerProblem.class)
				.satisfies(failure -> assertThat(getStackTrace(failure)).doesNotContain(SCA_ORGANIZATION_NUMBER, PERSONAL_IDENTITY_NUMBER));
		}

		assertThat(circuitBreakerRegistry.circuitBreaker("legalentity").getState()).isEqualTo(CircuitBreaker.State.OPEN);
		assertThat(circuitBreakerRegistry.circuitBreaker("citizen").getState()).isEqualTo(CircuitBreaker.State.OPEN);
		assertThatThrownBy(() -> legalEntityIntegration.getPartyId(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER))
			.isInstanceOf(CallNotPermittedException.class)
			.satisfies(failure -> assertThat(transientFailures.isOutage(failure)).isTrue());
	}

	@Test
	void throwsATimeoutAsAnOutageWithoutTheOrganizationNumberAndOpensTheCircuitBreaker() {
		stubFor(get(urlPathMatching(LEGAL_ENTITY + "/.*")).willReturn(okJson("\"" + SCA_PARTY_ID + "\"").withFixedDelay(1500)));

		for (var i = 0; i < minimumNumberOfCalls("legalentity"); i++) {
			assertThatThrownBy(() -> legalEntityIntegration.getPartyId(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER))
				.isInstanceOf(IntegrationOutageException.class)
				.hasMessage("legalentity did not answer")
				.satisfies(failure -> {
					assertThat(getStackTrace(failure)).doesNotContain(SCA_ORGANIZATION_NUMBER);
					assertThat(transientFailures.isOutage(failure)).isTrue();
				});
		}

		assertThat(circuitBreakerRegistry.circuitBreaker("legalentity").getState()).isEqualTo(CircuitBreaker.State.OPEN);
	}

	@Test
	void retriesABodyThatBreaksOffAsAServerError() {
		// 200 OK, then a chunk that is not one, and the connection closes
		stubFor(get(urlPathEqualTo(LEGAL_ENTITY + "/" + SCA_PARTY_ID)).willReturn(aResponse().withFault(Fault.MALFORMED_RESPONSE_CHUNK)));

		assertThatThrownBy(() -> legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, SCA_PARTY_ID))
			.isInstanceOf(IntegrationOutageException.class)
			.hasMessage("legalentity did not answer")
			.hasCauseInstanceOf(ProtocolException.class)
			.satisfies(failure -> {
				assertThat(transientFailures.isTransient(failure)).isTrue();
				assertThat(transientFailures.isOutage(failure)).isFalse();
			});
	}

	@Test
	void leavesTheCallsOutOfThePayloadLog() {
		stubCitizen();
		stubLegalEntity();

		citizenIntegration.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_IDENTITY_NUMBER));
		citizenIntegration.getCitizen(MUNICIPALITY_ID, PARTY_ID);
		citizenIntegration.getCitizens(MUNICIPALITY_ID, List.of(PARTY_ID));
		legalEntityIntegration.getPartyId(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER);
		legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, SCA_PARTY_ID);
		legalEntityIntegration.getOfficers(MUNICIPALITY_ID, SCA_ORGANIZATION_NUMBER);

		assertThat(payloadLog.list).isEmpty();

		// The payload log is on: a request to the service itself, on a path that dept44 does not leave out, is logged
		webTestClient.get().uri("/" + MUNICIPALITY_ID + "/payload-log-control").exchange().expectStatus().isNotFound();

		assertThat(payloadLog.list).isNotEmpty();
	}

	private int minimumNumberOfCalls(final String circuitBreaker) {
		return circuitBreakerRegistry.circuitBreaker(circuitBreaker).getCircuitBreakerConfig().getMinimumNumberOfCalls();
	}

	private static void stubCitizen() {
		stubFor(post(urlPathEqualTo(CITIZEN + "/guid/batch"))
			.willReturn(okJson("[{\"personNumber\":\"%s\",\"personId\":\"%s\",\"success\":true}]".formatted(PERSONAL_IDENTITY_NUMBER, PARTY_ID))));
		stubFor(get(urlPathEqualTo(CITIZEN + "/" + PARTY_ID)).willReturn(okJson(citizen())));
		stubFor(post(urlPathEqualTo(CITIZEN + "/batch")).willReturn(okJson("[" + citizen() + "]")));
	}

	private static void stubLegalEntity() {
		stubFor(get(urlPathEqualTo(LEGAL_ENTITY + "/" + SCA_ORGANIZATION_NUMBER + "/guid"))
			.willReturn(aResponse().withHeader("Content-Type", "text/plain").withBody("\"" + SCA_PARTY_ID + "\"")));
		stubFor(get(urlPathEqualTo(LEGAL_ENTITY + "/" + SCA_PARTY_ID)).willReturn(okJson(scaJson())));
		stubFor(get(urlPathEqualTo(LEGAL_ENTITY + "/engagements/organization/" + SCA_ORGANIZATION_NUMBER)).willReturn(okJson("""
			{"engagements":[{"name":"Tolvansson, Tolvan","identity":{"code":"191212121212","type":"PERSONNUMMER"},
			"relations":[{"description":"Styrelseledamot","code":"LE","type":"FUNCTION"},{"description":"Verkställande direktör","code":"VD","type":"FUNCTION"}]}]}
			""")));
	}

	/**
	 * A problem whose detail holds both kinds of legalId, as LegalEntity's and Citizen's detail can.
	 */
	private static ResponseDefinitionBuilder problem(final int status) {
		return aResponse()
			.withStatus(status)
			.withHeader("Content-Type", "application/problem+json")
			.withBody("{\"title\":\"Failed\",\"status\":%d,\"detail\":\"Nothing for %s or %s\"}".formatted(status, SCA_ORGANIZATION_NUMBER, PERSONAL_IDENTITY_NUMBER));
	}

	/**
	 * A 401 that dept44 retries once with a new token.
	 */
	private static ResponseDefinitionBuilder invalidToken() {
		return problem(401).withHeader("WWW-Authenticate", "Bearer error=\"invalid_token\"");
	}

	/**
	 * A person as Citizen gives it, with an address whose registration time has no offset.
	 */
	private static String citizen() {
		return """
			{"personId":"%s","givenname":"Test","lastname":"Testsson","gender":"K","civilStatus":"OG","nrDate":"20100601",
			"classified":"N","protectedNR":"N","addresses":[{"status":"Current","nrDate":"2010-06-01T00:00:00","realEstateDescription":"SUNDSVALL 1:1",
			"co":null,"address":"STORGATAN 1","addressArea":"STORGATAN","addressNumber":"1","addressLetter":null,"appartmentNumber":"1001",
			"postalCode":"850 00","city":"SUNDSVALL","county":"22","municipality":"81","country":"SVERIGE","emigrated":false,
			"addressType":"POPULATION_REGISTRATION_ADDRESS","xCoordLocal":0,"yCoordLocal":0}]}
			""".formatted(PARTY_ID);
	}
}
