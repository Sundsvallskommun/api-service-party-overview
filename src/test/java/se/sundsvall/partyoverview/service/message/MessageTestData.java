package se.sundsvall.partyoverview.service.message;

import generated.se.sundsvall.partyoverview.Activity;
import generated.se.sundsvall.partyoverview.Address;
import generated.se.sundsvall.partyoverview.AddressType;
import generated.se.sundsvall.partyoverview.ContactChannel;
import generated.se.sundsvall.partyoverview.ContactChannelType;
import generated.se.sundsvall.partyoverview.ObjectDetails;
import generated.se.sundsvall.partyoverview.ObjectMessage;
import generated.se.sundsvall.partyoverview.ObjectType;
import generated.se.sundsvall.partyoverview.Operation;
import generated.se.sundsvall.partyoverview.Party;
import generated.se.sundsvall.partyoverview.PartyType;
import generated.se.sundsvall.partyoverview.PerformedBy;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import se.sundsvall.dept44.exception.ServerProblem;
import se.sundsvall.partyoverview.integration.IntegrationOutageException;
import se.sundsvall.partyoverview.integration.legalentity.model.EnterpriseProfile;
import se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity;

import static org.springframework.http.HttpStatus.BAD_GATEWAY;

/**
 * The parties, numbers and messages that the tests of the message flow use. Every partyId starts with
 * {@value #TEST_PARTY_ID_PREFIX}, so that the tests' rows in other municipalities can be found.
 */
final class MessageTestData {

	static final String MUNICIPALITY_ID = "2262";
	static final String OTHER_MUNICIPALITY_ID = "2281";
	static final String SOURCE = "CASE_DATA";
	static final String OTHER_SOURCE = "SUPPORT_MANAGEMENT";
	static final String OBJECT_ID = "errand-1";
	static final String OTHER_OBJECT_ID = "errand-2";
	static final OffsetDateTime SOURCE_MODIFIED = OffsetDateTime.parse("2026-11-20T09:15:30.123Z");

	static final String TEST_PARTY_ID_PREFIX = "3f2b1c4d-";
	static final String P1 = "3f2b1c4d-0000-4000-8000-000000000001";
	static final String P2 = "3f2b1c4d-0000-4000-8000-000000000002";
	static final String P3 = "3f2b1c4d-0000-4000-8000-000000000003";
	static final String P4 = "3f2b1c4d-0000-4000-8000-000000000004";
	static final String COMPANY = "3f2b1c4d-0000-4000-8000-0000000000c1";
	static final String SOLE_TRADER = "3f2b1c4d-0000-4000-8000-0000000000c2";
	static final String OWNER = "3f2b1c4d-0000-4000-8000-0000000000a1";

	static final String PERSONAL_NUMBER = "199001012385";
	static final String SOLE_TRADER_NUMBER = "9001012385";
	static final String UNKNOWN_PERSONAL_NUMBER = "199001019999";
	static final String ORGANIZATION_NUMBER = "5560000001";
	static final String OTHER_ORGANIZATION_NUMBER = "5560000019";

	static final EnterpriseProfile PROFILE = new EnterpriseProfile("49", "Övriga aktiebolag", "Aktiebolag", "2262", "Timrå kommun", null, null, null, null, "8",
		"200–499 anställda", null, null, null, 1, null, "info@foretaget.se", null, List.of(), List.of());

	private MessageTestData() {}

	/**
	 * @return the failures where Citizen or LegalEntity gives no answer: an outage, a 5xx and an open circuit breaker
	 */
	static Stream<RuntimeException> noAnswers() {
		return Stream.of(new IntegrationOutageException("no answer"), new ServerProblem(BAD_GATEWAY, "5xx"),
			CallNotPermittedException.createCallNotPermittedException(CircuitBreaker.ofDefaults("citizen")));
	}

	static LegalEntity legalEntity(final String partyId, final String organizationNumber) {
		return new LegalEntity(partyId, organizationNumber, "Företaget AB", List.of(), PROFILE);
	}

	static ObjectMessage update(final long version, final Party... parties) {
		return new ObjectMessage()
			.withOperation(Operation.UPDATE)
			.withObjectType(ObjectType.ERRAND)
			.withMunicipalityId(MUNICIPALITY_ID)
			.withNamespace("MY_NS")
			.withObjectId(OBJECT_ID)
			.withVersion(version)
			.withSourceModified(SOURCE_MODIFIED.plusMinutes(version))
			.withActivities(new ArrayList<>(List.of(new Activity()
				.withType("STATUS_CHANGED")
				.withDescription("Status " + version)
				.withPerformedBy(new PerformedBy().withType("AD_ACCOUNT").withValue("joe01doe"))
				.withOccurredAt(SOURCE_MODIFIED.plusMinutes(version)))))
			.withObject(new ObjectDetails()
				.withReference("KC-1")
				.withTitle("Title " + version)
				.withCategory("CATEGORY")
				.withStatus("ONGOING"))
			.withParties(new ArrayList<>(List.of(parties)));
	}

	static ObjectMessage delete(final long version) {
		return new ObjectMessage()
			.withOperation(Operation.DELETE)
			.withObjectType(ObjectType.ERRAND)
			.withMunicipalityId(MUNICIPALITY_ID)
			.withObjectId(OBJECT_ID)
			.withVersion(version);
	}

	/**
	 * @return a {@code CUSTOMER UPDATE} in the namespace {@code MY_NS}, without objectId
	 */
	static ObjectMessage customerUpdate(final long version, final Party customer) {
		return new ObjectMessage()
			.withOperation(Operation.UPDATE)
			.withObjectType(ObjectType.CUSTOMER)
			.withMunicipalityId(MUNICIPALITY_ID)
			.withNamespace("MY_NS")
			.withVersion(version)
			.withSourceModified(SOURCE_MODIFIED.plusMinutes(version))
			.withParties(new ArrayList<>(List.of(customer)));
	}

	/**
	 * @return a {@code CUSTOMER DELETE} without objectId
	 */
	static ObjectMessage customerDelete(final long version, final Party customer) {
		return new ObjectMessage()
			.withOperation(Operation.DELETE)
			.withObjectType(ObjectType.CUSTOMER)
			.withMunicipalityId(MUNICIPALITY_ID)
			.withVersion(version)
			.withParties(new ArrayList<>(List.of(customer)));
	}

	static Party privateParty(final String partyId, final String... roles) {
		return new Party()
			.withPartyId(UUID.fromString(partyId))
			.withPartyType(PartyType.PRIVATE)
			.withRoles(new ArrayList<>(List.of(roles)));
	}

	static Party enterpriseParty(final String partyId, final String... roles) {
		return new Party()
			.withPartyId(UUID.fromString(partyId))
			.withPartyType(PartyType.ENTERPRISE)
			.withRoles(new ArrayList<>(List.of(roles)));
	}

	static Party legalIdParty(final PartyType partyType, final String legalId, final String... roles) {
		return new Party()
			.withLegalId(legalId)
			.withPartyType(partyType)
			.withRoles(new ArrayList<>(List.of(roles)));
	}

	static Party partyWithoutId(final String... roles) {
		return new Party().withRoles(new ArrayList<>(List.of(roles)));
	}

	static Address address(final AddressType type, final String street) {
		return new Address().withType(type).withStreet(street).withCity("Timrå");
	}

	static ContactChannel channel(final ContactChannelType type, final String value) {
		return new ContactChannel().withType(type).withValue(value);
	}
}
