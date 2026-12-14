package se.sundsvall.partyoverview.service.mapper;

import generated.se.sundsvall.partyoverview.Activity;
import generated.se.sundsvall.partyoverview.Address;
import generated.se.sundsvall.partyoverview.ContactChannel;
import generated.se.sundsvall.partyoverview.ContactChannelType;
import generated.se.sundsvall.partyoverview.ObjectDetails;
import generated.se.sundsvall.partyoverview.ObjectMessage;
import generated.se.sundsvall.partyoverview.Party;
import generated.se.sundsvall.partyoverview.PerformedBy;
import generated.se.sundsvall.partyoverview.Protection;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ChannelEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.Operation;
import se.sundsvall.partyoverview.integration.db.model.PartyType;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;

import static generated.se.sundsvall.partyoverview.AddressType.INVOICE_ADDRESS;
import static generated.se.sundsvall.partyoverview.AddressType.POSTAL_ADDRESS;
import static generated.se.sundsvall.partyoverview.AddressType.VISITING_ADDRESS;
import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.partyoverview.integration.db.model.ChannelType.EMAIL;
import static se.sundsvall.partyoverview.integration.db.model.ChannelType.PHONE;

class ObjectChangeMapperTest {

	private static final OffsetDateTime SOURCE_MODIFIED = OffsetDateTime.parse("2026-11-20T09:15:30.123Z");
	private static final UUID PARTY_ID = UUID.fromString("8E2C9F0B-5A3D-4C11-9D0E-2F1B7A6C4D21");

	@Test
	void mapsTheEnvelopeAndTheObject() {
		final var message = new ObjectMessage()
			.withOperation(generated.se.sundsvall.partyoverview.Operation.UPDATE)
			.withObjectType(generated.se.sundsvall.partyoverview.ObjectType.CONTRACT)
			.withMunicipalityId("2281")
			.withNamespace("MY_NS")
			.withObjectId("contract-1")
			.withVersion(12L)
			.withSourceModified(SOURCE_MODIFIED)
			.withActivities(new ArrayList<>(Arrays.asList(new Activity()
				.withType(" STATUS_CHANGED ")
				.withDescription(" Status changed ")
				.withPerformedBy(new PerformedBy().withType(" AD_ACCOUNT ").withValue(" "))
				.withOccurredAt(SOURCE_MODIFIED), null, new Activity().withType("CREATED").withOccurredAt(SOURCE_MODIFIED))))
			.withObject(new ObjectDetails()
				.withReference("KC-1")
				.withTitle("Title")
				.withCategory("CATEGORY")
				.withStatus("ONGOING")
				.withValidFrom(LocalDate.of(2026, 1, 1))
				.withValidTo(LocalDate.of(2027, 12, 31))
				.withSourceCreated(SOURCE_MODIFIED.minusDays(2)));

		final var change = ObjectChangeMapper.toObjectChange("CASE_DATA", "message-id", "request-id", message);

		assertThat(change.source()).isEqualTo("CASE_DATA");
		assertThat(change.messageId()).isEqualTo("message-id");
		assertThat(change.requestId()).isEqualTo("request-id");
		assertThat(change.operation()).isEqualTo(Operation.UPDATE);
		assertThat(change.objectType()).isEqualTo(ObjectType.CONTRACT);
		assertThat(change.municipalityId()).isEqualTo("2281");
		assertThat(change.namespace()).isEqualTo("MY_NS");
		assertThat(change.objectId()).isEqualTo("contract-1");
		assertThat(change.version()).isEqualTo(12L);
		assertThat(change.sourceModified()).isEqualTo(SOURCE_MODIFIED);
		assertThat(change.reference()).isEqualTo("KC-1");
		assertThat(change.title()).isEqualTo("Title");
		assertThat(change.category()).isEqualTo("CATEGORY");
		assertThat(change.status()).isEqualTo("ONGOING");
		assertThat(change.validFrom()).isEqualTo(LocalDate.of(2026, 1, 1));
		assertThat(change.validTo()).isEqualTo(LocalDate.of(2027, 12, 31));
		assertThat(change.sourceCreated()).isEqualTo(SOURCE_MODIFIED.minusDays(2));
		assertThat(change.activities()).containsExactly(
			new se.sundsvall.partyoverview.service.model.Activity("STATUS_CHANGED", "Status changed", "AD_ACCOUNT", null, SOURCE_MODIFIED),
			new se.sundsvall.partyoverview.service.model.Activity("CREATED", null, null, null, SOURCE_MODIFIED));
		assertThat(change.parties()).isEmpty();
	}

	@Test
	void mapsADeleteWithoutObjectAndParties() {
		final var message = new ObjectMessage()
			.withOperation(generated.se.sundsvall.partyoverview.Operation.DELETE)
			.withObjectType(generated.se.sundsvall.partyoverview.ObjectType.ERRAND)
			.withMunicipalityId("2281")
			.withObjectId("errand-1")
			.withVersion(3L);

		final var change = ObjectChangeMapper.toObjectChange("CASE_DATA", "message-id", null, message);

		assertThat(change.operation()).isEqualTo(Operation.DELETE);
		assertThat(change.reference()).isNull();
		assertThat(change.sourceCreated()).isNull();
		assertThat(change.activities()).isEmpty();
		assertThat(change.parties()).isEmpty();
	}

	@Test
	void mapsAPartyWithPartyIdInLowerCaseWithoutItsLegalId() {
		final var party = ObjectChangeMapper.toPartyChange(new Party()
			.withPartyId(PARTY_ID)
			.withLegalId("5591628136")
			.withPartyType(generated.se.sundsvall.partyoverview.PartyType.ENTERPRISE)
			.withRoles(new ArrayList<>(Arrays.asList(" Applicant ", "APPLICANT", " ", null)))
			.withName("  Företaget AB ")
			.withProtection(Protection.PROTECTED_REGISTRATION));

		assertThat(party.partyId()).isEqualTo("8e2c9f0b-5a3d-4c11-9d0e-2f1b7a6c4d21");
		assertThat(party.legalId()).isNull();
		assertThat(party.partyType()).isEqualTo(PartyType.ENTERPRISE);
		assertThat(party.roles()).containsExactly("Applicant", "APPLICANT", "");
		assertThat(party.name()).isEqualTo("Företaget AB");
		assertThat(party.protection()).isEqualTo(ProtectionLevel.PROTECTED_REGISTRATION);
		assertThat(party.addresses()).isEmpty();
		assertThat(party.channels()).isEmpty();
		assertThat(party).hasToString("PartyChange{partyType=ENTERPRISE, roles=[Applicant, APPLICANT, ], protection=PROTECTED_REGISTRATION}");
	}

	@Test
	void keepsTheLegalIdOfAPartyWithoutPartyId() {
		final var party = ObjectChangeMapper.toPartyChange(new Party()
			.withLegalId("199001012385")
			.withPartyType(generated.se.sundsvall.partyoverview.PartyType.PRIVATE));

		assertThat(party.partyId()).isNull();
		assertThat(party.legalId()).isEqualTo("199001012385");
		assertThat(party.roles()).isEmpty();
		assertThat(party.toString()).doesNotContain("199001012385");
	}

	@Test
	void aBlankLegalIdCountsAsMissing() {
		final var party = ObjectChangeMapper.toPartyChange(new Party().withLegalId("  ").withName(" "));

		assertThat(party.legalId()).isNull();
		assertThat(party.partyType()).isNull();
		assertThat(party.name()).isNull();
		assertThat(party.protection()).isNull();
	}

	@Test
	void trimsAddressesAndLeavesOutEmptyAndRepeatedOnes() {
		final var party = ObjectChangeMapper.toPartyChange(new Party().withAddresses(new ArrayList<>(Arrays.asList(
			new Address().withType(POSTAL_ADDRESS).withStreet(" "),
			new Address().withType(VISITING_ADDRESS).withCareOf(" c/o ").withStreet(" Storgatan 1 ").withPostalCode(" 85102 ").withCity(" Sundsvall ")
				.withCountry(" Sverige "),
			null,
			new Address().withType(VISITING_ADDRESS).withCareOf("c/o").withStreet("Storgatan 1").withPostalCode("85102").withCity("Sundsvall").withCountry("Sverige"),
			new Address().withType(INVOICE_ADDRESS).withCareOf("c/o").withStreet("Storgatan 1").withPostalCode("85102").withCity("Sundsvall").withCountry("Sverige")))));

		assertThat(party.addresses()).containsExactly(
			AddressEmbeddable.create().withAddressType(se.sundsvall.partyoverview.integration.db.model.AddressType.VISITING_ADDRESS).withCareOf("c/o")
				.withStreet("Storgatan 1").withPostalCode("85102").withCity("Sundsvall").withCountry("Sverige"),
			AddressEmbeddable.create().withAddressType(se.sundsvall.partyoverview.integration.db.model.AddressType.INVOICE_ADDRESS).withCareOf("c/o")
				.withStreet("Storgatan 1").withPostalCode("85102").withCity("Sundsvall").withCountry("Sverige"));
	}

	@Test
	void trimsChannelsAndKeepsEachOnce() {
		final var party = ObjectChangeMapper.toPartyChange(new Party().withContactChannels(new ArrayList<>(Arrays.asList(
			new ContactChannel().withType(ContactChannelType.EMAIL).withValue("Anna@x.se"),
			new ContactChannel().withType(ContactChannelType.EMAIL).withValue("anna@x.se"),
			new ContactChannel().withType(ContactChannelType.PHONE).withValue("x"),
			new ContactChannel().withType(ContactChannelType.PHONE).withValue("x "),
			new ContactChannel().withType(ContactChannelType.EMAIL).withValue("x"),
			new ContactChannel().withType(ContactChannelType.PHONE).withValue("   "),
			null))));

		assertThat(party.channels()).containsExactly(
			ChannelEmbeddable.create().withType(EMAIL).withValue("Anna@x.se"),
			ChannelEmbeddable.create().withType(EMAIL).withValue("anna@x.se"),
			ChannelEmbeddable.create().withType(PHONE).withValue("x"),
			ChannelEmbeddable.create().withType(EMAIL).withValue("x"));
	}

	@Test
	void partyChangeListsCannotBeChanged() {
		final var party = ObjectChangeMapper.toPartyChange(new Party().withRoles(new ArrayList<>(List.of("A"))));

		assertThat(party.roles()).isUnmodifiable();
		assertThat(party.addresses()).isUnmodifiable();
		assertThat(party.channels()).isUnmodifiable();
		assertThat(party.withPartyId("p").partyId()).isEqualTo("p");
	}
}
