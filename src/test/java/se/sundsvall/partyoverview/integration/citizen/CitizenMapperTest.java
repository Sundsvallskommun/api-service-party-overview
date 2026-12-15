package se.sundsvall.partyoverview.integration.citizen;

import generated.se.sundsvall.citizen.CitizenAddress;
import generated.se.sundsvall.citizen.CitizenExtended;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.AddressType;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POPULATION_REGISTRATION_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.SEPARATE_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.PROTECTED_REGISTRATION;

@ExtendWith(OutputCaptureExtension.class)
class CitizenMapperTest {

	private static final String PARTY_ID = "8a6a3ef6-e0b0-4e46-b4c0-3a5b1f7c6a10";

	/**
	 * One case per row in the table in §5.4. The row for a missing person is decided by the caller.
	 */
	@ParameterizedTest(name = "protectedNR {0} and classified {1} is {2}")
	@CsvSource(nullValues = "null", value = {
		"J, J, PROTECTED_REGISTRATION",
		"N, J, SECRECY_MARKING",
		"Y, J, SECRECY_MARKING",
		"N, N, NONE",
		"null, null, NONE",
		"Y, N, UNKNOWN",
		"null, Y, UNKNOWN",
		"Y, Y, UNKNOWN"
	})
	void interpretsTheFlags(final String protectedNr, final String classified, final ProtectionLevel expected) {
		final var citizen = new CitizenExtended().protectedNR(protectedNr).classified(classified);

		assertThat(CitizenMapper.toCitizen(PARTY_ID, citizen).protectionLevel()).isEqualTo(expected);
	}

	@Test
	void logsAFlagWithAnotherValueWithoutTheValue(final CapturedOutput output) {
		final var citizen = new CitizenExtended().protectedNR("N").classified("Sekretess");

		assertThat(CitizenMapper.toCitizen(PARTY_ID, citizen).classified()).isEqualTo("Sekretess");
		assertThat(output.getAll())
			.contains("Citizen's classified has a value other than J and N, so the person's protection is UNKNOWN")
			.doesNotContain("Sekretess", PARTY_ID);
	}

	@Test
	void mapsTheNameAndAddressAlsoOfAProtectedPerson() {
		final var citizen = new CitizenExtended()
			.personId(UUID.fromString(PARTY_ID))
			.givenname(" Test ")
			.lastname("Testsson ")
			.classified(" N ")
			.protectedNR("J")
			.addresses(List.of(new CitizenAddress()
				.addressType("POPULATION_REGISTRATION_ADDRESS")
				.co(" c/o Andersson ")
				.address("STORGATAN 1")
				.postalCode("850 00")
				.city("SUNDSVALL")
				.country("SVERIGE")));

		final var result = CitizenMapper.toCitizen(PARTY_ID, citizen);

		assertThat(result.partyId()).isEqualTo(PARTY_ID);
		assertThat(result.protectionLevel()).isEqualTo(PROTECTED_REGISTRATION);
		assertThat(result.classified()).isEqualTo("N");
		assertThat(result.protectedNr()).isEqualTo("J");
		assertThat(result.name()).isEqualTo("Test Testsson");
		assertThat(result.addresses()).containsExactly(address(POPULATION_REGISTRATION_ADDRESS, "c/o Andersson", "STORGATAN 1", "850 00", "SUNDSVALL", "SVERIGE"));
	}

	@Test
	void turnsEmptyValuesIntoNull() {
		final var citizen = new CitizenExtended()
			.personId(UUID.fromString(PARTY_ID))
			.givenname(" ")
			.lastname("")
			.classified("  ")
			.protectedNR("");

		final var result = CitizenMapper.toCitizen(PARTY_ID, citizen);

		assertThat(result.name()).isNull();
		assertThat(result.classified()).isNull();
		assertThat(result.protectedNr()).isNull();
		assertThat(result.addresses()).isEmpty();
	}

	@Test
	void usesOnlyAGivenNameOrALastName() {
		assertThat(CitizenMapper.toCitizen(PARTY_ID, new CitizenExtended().givenname("Test")).name()).isEqualTo("Test");
		assertThat(CitizenMapper.toCitizen(PARTY_ID, new CitizenExtended().lastname("Testsson")).name()).isEqualTo("Testsson");
	}

	@Test
	void usesOnlyTheFirstPopulationRegistrationAddressThatIsNotEmpty() {
		final var addresses = new ArrayList<CitizenAddress>();
		addresses.add(null);
		addresses.add(new CitizenAddress().addressType("POSTAL_ADDRESS").address("BOX 1").city("SUNDSVALL"));
		addresses.add(new CitizenAddress().addressType("POPULATION_REGISTRATION_ADDRESS").address(" ").city(""));
		addresses.add(new CitizenAddress().addressType(" population_registration_address ").address("STORGATAN 2").city("SUNDSVALL"));
		addresses.add(new CitizenAddress().addressType("POPULATION_REGISTRATION_ADDRESS").address("STORGATAN 3").city("SUNDSVALL"));
		addresses.add(new CitizenAddress().address("STORGATAN 4"));

		final var result = CitizenMapper.toCitizen(PARTY_ID, new CitizenExtended().addresses(addresses));

		assertThat(result.addresses()).containsExactly(address(POPULATION_REGISTRATION_ADDRESS, null, "STORGATAN 2", null, "SUNDSVALL", null));
	}

	@Test
	void aSeparateAddressThatIsNotEmptyGoesBeforeThePopulationRegistrationAddress() {
		final var registration = new CitizenAddress().addressType("POPULATION_REGISTRATION_ADDRESS").address("STORGATAN 2").city("SUNDSVALL");
		final var emptySeparate = new CitizenAddress().addressType("SEPARATE_ADDRESS").address(" ").city("");
		final var separate = new CitizenAddress().addressType(" separate_address ").address("BOX 5").postalCode("851 85").city("SUNDSVALL");

		assertThat(CitizenMapper.toCitizen(PARTY_ID, new CitizenExtended().addresses(List.of(registration, emptySeparate, separate))).addresses())
			.containsExactly(address(SEPARATE_ADDRESS, null, "BOX 5", "851 85", "SUNDSVALL", null));
		assertThat(CitizenMapper.toCitizen(PARTY_ID, new CitizenExtended().addresses(List.of(emptySeparate, registration))).addresses())
			.containsExactly(address(POPULATION_REGISTRATION_ADDRESS, null, "STORGATAN 2", null, "SUNDSVALL", null));
	}

	@Test
	void skipsPersonsWithoutPersonIdInABatch() {
		final var citizens = new ArrayList<CitizenExtended>();
		citizens.add(null);
		citizens.add(new CitizenExtended().givenname("Without id"));
		citizens.add(new CitizenExtended().personId(UUID.fromString(PARTY_ID)).givenname("Test"));

		assertThat(CitizenMapper.toCitizens(citizens)).singleElement().satisfies(citizen -> {
			assertThat(citizen.partyId()).isEqualTo(PARTY_ID);
			assertThat(citizen.name()).isEqualTo("Test");
		});
	}

	private static AddressEmbeddable address(final AddressType type, final String careOf, final String street, final String postalCode, final String city,
		final String country) {
		return AddressEmbeddable.create().withAddressType(type).withCareOf(careOf).withStreet(street).withPostalCode(postalCode).withCity(city).withCountry(country);
	}
}
