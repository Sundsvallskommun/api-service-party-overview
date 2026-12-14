package se.sundsvall.partyoverview.service.mapper;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import se.sundsvall.partyoverview.api.model.Address;
import se.sundsvall.partyoverview.api.model.EnterpriseProfile;
import se.sundsvall.partyoverview.api.model.NamedCode;
import se.sundsvall.partyoverview.api.model.Proceeding;
import se.sundsvall.partyoverview.api.model.SniCode;
import se.sundsvall.partyoverview.api.model.Workplace;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseProceedingEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseProfileEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceSniCodeEntity;

import static java.time.ZoneId.systemDefault;
import static org.assertj.core.api.Assertions.assertThat;

class EnterpriseMapperTest {

	@Test
	void toEnterpriseProfile() {
		final var fetched = OffsetDateTime.now(systemDefault());
		final var profile = EnterpriseProfileEntity.create()
			.withLegalFormCode("49")
			.withLegalFormName("Övriga aktiebolag")
			.withCompanyForm("Aktiebolag")
			.withRegisteredOfficeMunicipalityCode("2281")
			.withRegisteredOfficeMunicipalityName("Sundsvall kommun")
			.withRegistered(LocalDate.of(1989, 12, 15))
			.withDeregistered(LocalDate.of(2026, 6, 30))
			.withDeregistrationReasonCode("FU")
			.withDeregistrationReasonName("Fusion")
			.withEmployeeSizeCode("8")
			.withEmployeeSizeName("200–499 anställda")
			.withRevenueSizeCode("16")
			.withRevenueSizeName("100000 - 499999 tkr")
			.withRevenueYear(2024)
			.withWorkplaceCount(10)
			.withBusinessDescription("Bolaget skall äga och förvalta aktier")
			.withEmail("info@example.com")
			.withPhoneNumber("060-19 10 00")
			.withFetched(fetched);
		final var proceedings = List.of(EnterpriseProceedingEntity.create().withCode("KK").withName("Konkurs").withStarted(LocalDate.of(2026, 3, 1)));
		final var sniCodes = List.of(new se.sundsvall.partyoverview.integration.legalentity.model.SniCode("70100", "Verksamheter som utövas av huvudkontor"));

		assertThat(EnterpriseMapper.toEnterpriseProfile(profile, proceedings, sniCodes)).isEqualTo(EnterpriseProfile.create()
			.withLegalForm(namedCode("49", "Övriga aktiebolag"))
			.withCompanyForm("Aktiebolag")
			.withRegisteredOfficeMunicipality(namedCode("2281", "Sundsvall kommun"))
			.withRegistered(LocalDate.of(1989, 12, 15))
			.withDeregistered(LocalDate.of(2026, 6, 30))
			.withDeregistrationReason(namedCode("FU", "Fusion"))
			.withProceedings(List.of(Proceeding.create().withCode("KK").withName("Konkurs").withStarted(LocalDate.of(2026, 3, 1))))
			.withEmployeeSize(namedCode("8", "200–499 anställda"))
			.withRevenueSize(namedCode("16", "100000 - 499999 tkr"))
			.withRevenueYear(2024)
			.withWorkplaceCount(10)
			.withBusinessDescription("Bolaget skall äga och förvalta aktier")
			.withEmail("info@example.com")
			.withPhoneNumber("060-19 10 00")
			.withSniCodes(List.of(SniCode.create().withCode("70100").withName("Verksamheter som utövas av huvudkontor")))
			.withFetched(fetched));
	}

	@Test
	void toEnterpriseProfileWithoutValues() {
		// A code without a name, and a name without a code, are shown. A code without both is left out.
		final var entity = EnterpriseProfileEntity.create().withLegalFormCode("49").withEmployeeSizeName("200–499 anställda");

		final var profile = EnterpriseMapper.toEnterpriseProfile(entity, List.of(), List.of());

		assertThat(profile).isEqualTo(EnterpriseProfile.create()
			.withLegalForm(namedCode("49", null))
			.withEmployeeSize(namedCode(null, "200–499 anställda"))
			.withProceedings(List.of())
			.withSniCodes(List.of()));
	}

	@Test
	void toWorkplace() {
		final var workplace = EnterpriseWorkplaceEntity.create()
			.withCfarNumber("47331574")
			.withName("SCA-HÄLSAN")
			.withMainWorkplace(true)
			.withPhoneNumber("060194100")
			.withEmployeeSizeCode("3")
			.withEmployeeSizeName("5-9 anställda");
		final var addresses = List.of(Address.create().withType("VISITING_ADDRESS").withStreet("Storgatan 1"));
		final var sniCodes = List.of(EnterpriseWorkplaceSniCodeEntity.create().withSniCode("86212").withName("Företagshälsovård"));

		assertThat(EnterpriseMapper.toWorkplace(workplace, addresses, sniCodes)).isEqualTo(Workplace.create()
			.withCfarNumber("47331574")
			.withName("SCA-HÄLSAN")
			.withMainWorkplace(true)
			.withAddresses(addresses)
			.withPhoneNumber("060194100")
			.withEmployeeSize(namedCode("3", "5-9 anställda"))
			.withSniCodes(List.of(SniCode.create().withCode("86212").withName("Företagshälsovård"))));
	}

	private static NamedCode namedCode(final String code, final String name) {
		return NamedCode.create().withCode(code).withName(name);
	}
}
