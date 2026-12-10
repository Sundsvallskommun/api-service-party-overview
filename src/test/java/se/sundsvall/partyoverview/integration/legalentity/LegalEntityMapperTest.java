package se.sundsvall.partyoverview.integration.legalentity;

import generated.se.sundsvall.legalentity.LEAddress;
import generated.se.sundsvall.legalentity.LEPostAddress;
import generated.se.sundsvall.legalentity.LegalEntity2;
import generated.se.sundsvall.legalentity.LiquidationOrRestructuring;
import generated.se.sundsvall.legalentity.OrganizationEngagement;
import generated.se.sundsvall.legalentity.OrganizationEngagementRelation;
import generated.se.sundsvall.legalentity.OrganizationEngagements;
import generated.se.sundsvall.legalentity.OrganizationIdentity;
import generated.se.sundsvall.legalentity.Sni;
import generated.se.sundsvall.legalentity.Workplace;
import java.lang.reflect.RecordComponent;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.AddressType;
import se.sundsvall.partyoverview.integration.legalentity.model.EnterpriseProfile;
import se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity;
import se.sundsvall.partyoverview.integration.legalentity.model.Officer;
import se.sundsvall.partyoverview.integration.legalentity.model.Proceeding;
import se.sundsvall.partyoverview.integration.legalentity.model.SniCode;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POSTAL_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.VISITING_ADDRESS;
import static se.sundsvall.partyoverview.integration.legalentity.LegalEntityFixtures.SCA_ORGANIZATION_NUMBER;
import static se.sundsvall.partyoverview.integration.legalentity.LegalEntityFixtures.SCA_PARTY_ID;
import static se.sundsvall.partyoverview.integration.legalentity.LegalEntityFixtures.sca;

class LegalEntityMapperTest {

	@Test
	void mapsTheCompany() {
		final var result = map(sca());

		assertThat(result.partyId()).isEqualTo(SCA_PARTY_ID);
		assertThat(result.organizationNumber()).isEqualTo(SCA_ORGANIZATION_NUMBER);
		assertThat(result.isSoleTrader()).isFalse();
		assertThat(result.name()).isEqualTo("SCA Forest Products Aktiebolag");
		assertThat(result.addresses()).containsExactly(
			address(POSTAL_ADDRESS, null, null, "85188", "SUNDSVALL", null),
			address(VISITING_ADDRESS, null, "SKEPPARPLATSEN 1", "85234", "SUNDSVALL", null));
	}

	@Test
	void mapsTheProfile() {
		final var profile = map(sca()).profile();

		assertThat(profile.legalFormCode()).isEqualTo("49");
		assertThat(profile.legalFormName()).isEqualTo("Övriga aktiebolag");
		assertThat(profile.companyForm()).isEqualTo("Aktiebolag");
		assertThat(profile.registeredOfficeMunicipalityCode()).isEqualTo("2281");
		assertThat(profile.registeredOfficeMunicipalityName()).isEqualTo("Sundsvall kommun");
		assertThat(profile.registered()).isEqualTo(LocalDate.of(1989, 12, 15));
		assertThat(profile.deregistered()).isNull();
		assertThat(profile.deregistrationReasonCode()).isNull();
		assertThat(profile.deregistrationReasonName()).isNull();
		assertThat(profile.employeeSizeCode()).isEqualTo("8");
		assertThat(profile.employeeSizeName()).isEqualTo("200–499 anställda");
		assertThat(profile.revenueSizeCode()).isEqualTo("16");
		assertThat(profile.revenueSizeName()).isEqualTo("100000 - 499999 tkr");
		assertThat(profile.revenueYear()).isEqualTo(2024);
		assertThat(profile.workplaceCount()).isEqualTo(10);
		assertThat(profile.businessDescription()).startsWith("Bolaget skall äga och förvalta aktier");
		assertThat(profile.email()).isNull();
		assertThat(profile.phoneNumber()).isNull();
		assertThat(profile.proceedings()).isEmpty();
	}

	@Test
	void mapsTheWorkplaces() {
		final var workplaces = map(sca()).profile().workplaces();

		assertThat(workplaces).hasSize(10);
		assertThat(workplaces).filteredOn(se.sundsvall.partyoverview.integration.legalentity.model.Workplace::mainWorkplace).singleElement().satisfies(main -> {
			assertThat(main.cfarNumber()).isEqualTo("31107162");
			assertThat(main.name()).isNull();
			assertThat(main.employeeSizeCode()).isEqualTo("7");
			assertThat(main.employeeSizeName()).isEqualTo("100–199 anställda");
			assertThat(main.phoneNumber()).isNull();
			assertThat(main.sniCodes()).containsExactly(new SniCode("70100", "Verksamheter som utövas av huvudkontor"));
			assertThat(main.addresses()).containsExactly(
				address(POSTAL_ADDRESS, null, null, "85188", "SUNDSVALL", "Sverige"),
				address(VISITING_ADDRESS, null, "SKEPPARPLATSEN 1", "85234", "SUNDSVALL", null));
		});
		assertThat(workplaces.get(1).sniCodes()).extracting(SniCode::code).containsExactly("70100", "72190");
		assertThat(workplaces).extracting(se.sundsvall.partyoverview.integration.legalentity.model.Workplace::name)
			.containsExactly(null, null, "SCA-HÄLSAN", "Merlo", "Obbola", "Munksunds pappersbruk", "Tunadalshamnen", "Umeå C", "Bollsta sågverk", "Marieberg");
		assertThat(workplaces).flatExtracting(se.sundsvall.partyoverview.integration.legalentity.model.Workplace::sniCodes)
			.extracting(SniCode::code)
			.containsOnly("70100", "72190", "86212", "91012");
	}

	@Test
	void hasNeitherTheOrganizationNumberNorTheFreeTextsInTheProfile() {
		assertThat(Arrays.stream(EnterpriseProfile.class.getRecordComponents()).map(RecordComponent::getName))
			.doesNotContain("organizationNumber", "officers", "fullSignatureDescription");

		assertThat(map(sca()).toString()).doesNotContain(SCA_ORGANIZATION_NUMBER, "Tolvansson", "Testsson", "191212121212");
	}

	@ParameterizedTest
	@CsvSource({
		"62.010, 62010",
		"' 62 010 ', 62010",
		"'62.010 ', 62010",
		"70100, 70100"
	})
	void savesAnSniCodeWithoutDotsAndWhitespace(final String sniId, final String expected) {
		final var answer = new LegalEntity2().workplaces(List.of(new Workplace().sniCodes(List.of(new Sni().sniId(sniId).name(" Name ")))));

		assertThat(map(answer).profile().workplaces().getFirst().sniCodes()).containsExactly(new SniCode(expected, "Name"));
	}

	@Test
	void leavesOutAnEmptySniCode() {
		final var sniCodes = new ArrayList<Sni>();
		sniCodes.add(null);
		sniCodes.add(new Sni().sniId("     ").name(""));
		sniCodes.add(new Sni().sniId(".").name("Only a dot"));
		sniCodes.add(new Sni().name("No code"));
		sniCodes.add(new Sni().sniId("70100"));
		final var answer = new LegalEntity2().workplaces(List.of(new Workplace().sniCodes(sniCodes)));

		assertThat(map(answer).profile().workplaces().getFirst().sniCodes()).containsExactly(new SniCode("70100", null));
	}

	@Test
	void mapsTheProceedings() {
		final var proceedings = new ArrayList<LiquidationOrRestructuring>();
		proceedings.add(null);
		proceedings.add(new LiquidationOrRestructuring().code(" KK ").name("Konkurs").fromDate(LocalDate.of(2026, 3, 1)));
		proceedings.add(new LiquidationOrRestructuring().code(" ").name(""));

		assertThat(map(new LegalEntity2().liquidationOrRestructuring(proceedings)).profile().proceedings())
			.containsExactly(new Proceeding("KK", "Konkurs", LocalDate.of(2026, 3, 1)));
	}

	@Test
	void mapsAnEmptyCompany() {
		final var result = map(new LegalEntity2());

		assertThat(result.name()).isNull();
		assertThat(result.organizationNumber()).isNull();
		assertThat(result.addresses()).isEmpty();
		assertThat(result.profile().workplaces()).isEmpty();
		assertThat(result.profile().proceedings()).isEmpty();
		assertThat(result.profile().legalFormCode()).isNull();
		assertThat(result.profile().employeeSizeCode()).isNull();
		assertThat(result.profile().revenueSizeCode()).isNull();
	}

	@Test
	void joinsThePartsOfTheStreet() {
		final var postAddress = new LEPostAddress().coAdress(" c/o Test ").address1(" Box 1 ").address2("Plan 2").postalCode("85188").city("SUNDSVALL").country(" Sverige ");
		final var address = new LEAddress().addressArea("STORGATAN").adressNumber(" 1 ").postalCode("85230").city("SUNDSVALL").municipality("Sundsvall").county("Västernorrland");

		assertThat(map(new LegalEntity2().postAddress(postAddress).address(address)).addresses()).containsExactly(
			address(POSTAL_ADDRESS, "c/o Test", "Box 1, Plan 2", "85188", "SUNDSVALL", "Sverige"),
			address(VISITING_ADDRESS, null, "STORGATAN 1", "85230", "SUNDSVALL", null));
		assertThat(map(new LegalEntity2().postAddress(new LEPostAddress().address2("Plan 2")).address(new LEAddress().adressNumber("1"))).addresses())
			.extracting(AddressEmbeddable::getStreet).containsExactly("Plan 2", "1");
	}

	@Test
	void leavesOutAnAddressWhoseFieldsAreAllEmpty() {
		final var answer = new LegalEntity2()
			.postAddress(new LEPostAddress().coAdress(" ").address1("").country(""))
			.address(new LEAddress().municipality("Sundsvall").county("Västernorrland"));

		assertThat(map(answer).addresses()).isEmpty();
	}

	@Test
	void mapsTheOfficers() {
		final var engagements = new ArrayList<OrganizationEngagement>();
		engagements.add(new OrganizationEngagement()
			.name(" Tolvansson, Tolvan ")
			.identity(new OrganizationIdentity().code(" 191212121212 ").type("PERSONAL_IDENTITY_NUMBER"))
			.relations(List.of(
				new OrganizationEngagementRelation().description("Styrelseledamot").code("LE"),
				new OrganizationEngagementRelation().description(" "),
				new OrganizationEngagementRelation().description("Verkställande direktör").code("VD"))));
		engagements.add(new OrganizationEngagement()
			.name("Revisionsbyrån Exempel Aktiebolag")
			.identity(new OrganizationIdentity().code("5563793586").type("ORGANIZATION_NUMBER"))
			.relations(List.of(new OrganizationEngagementRelation().description("Revisor"))));
		engagements.add(new OrganizationEngagement().name("Without number or relations"));
		engagements.add(new OrganizationEngagement().name(" ").identity(new OrganizationIdentity().type("PERSONAL_IDENTITY_NUMBER")));
		engagements.add(null);

		final var result = LegalEntityMapper.toOfficers(new OrganizationEngagements().engagements(engagements));

		assertThat(result).containsExactly(
			new Officer("Tolvansson, Tolvan", "Styrelseledamot, Verkställande direktör", "191212121212", "PERSONAL_IDENTITY_NUMBER"),
			new Officer("Revisionsbyrån Exempel Aktiebolag", "Revisor", "5563793586", "ORGANIZATION_NUMBER"),
			new Officer("Without number or relations", null, null, null));
		assertThat(LegalEntityMapper.toOfficers(new OrganizationEngagements())).isEmpty();
	}

	@Test
	void doesNotWriteTheNumbersInToString() {
		final var officer = new Officer("Tolvansson, Tolvan", "Styrelseledamot", "191212121212", "PERSONAL_IDENTITY_NUMBER");
		final var soleTrader = map(new LegalEntity2().organizationNumber("191212121212").name("Tolvans firma"));

		assertThat(officer.toString()).doesNotContain("191212121212").contains("Tolvansson, Tolvan", "Styrelseledamot", "PERSONAL_IDENTITY_NUMBER");
		assertThat(soleTrader.toString()).doesNotContain("191212121212").contains(SCA_PARTY_ID, "Tolvans firma");
		assertThat(soleTrader.isSoleTrader()).isTrue();
	}

	private static LegalEntity map(final LegalEntity2 answer) {
		return LegalEntityMapper.toLegalEntity(SCA_PARTY_ID, answer);
	}

	private static AddressEmbeddable address(final AddressType type, final String careOf, final String street, final String postalCode, final String city,
		final String country) {
		return AddressEmbeddable.create().withAddressType(type).withCareOf(careOf).withStreet(street).withPostalCode(postalCode).withCity(city).withCountry(country);
	}
}
