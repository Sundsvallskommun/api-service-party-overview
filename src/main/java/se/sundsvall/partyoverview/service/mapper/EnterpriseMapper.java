package se.sundsvall.partyoverview.service.mapper;

import java.util.Collection;
import java.util.List;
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

public final class EnterpriseMapper {

	private EnterpriseMapper() {}

	/**
	 * @param  profile     the company's profile
	 * @param  proceedings the profile's proceedings, in the order they are shown
	 * @param  sniCodes    the company's SNI codes, its main business first
	 * @return             the profile
	 */
	public static EnterpriseProfile toEnterpriseProfile(final EnterpriseProfileEntity profile, final Collection<EnterpriseProceedingEntity> proceedings,
		final Collection<se.sundsvall.partyoverview.integration.legalentity.model.SniCode> sniCodes) {
		return EnterpriseProfile.create()
			.withLegalForm(toNamedCode(profile.getLegalFormCode(), profile.getLegalFormName()))
			.withCompanyForm(profile.getCompanyForm())
			.withRegisteredOfficeMunicipality(toNamedCode(profile.getRegisteredOfficeMunicipalityCode(), profile.getRegisteredOfficeMunicipalityName()))
			.withRegistered(profile.getRegistered())
			.withDeregistered(profile.getDeregistered())
			.withDeregistrationReason(toNamedCode(profile.getDeregistrationReasonCode(), profile.getDeregistrationReasonName()))
			.withProceedings(proceedings.stream()
				.map(proceeding -> Proceeding.create()
					.withCode(proceeding.getCode())
					.withName(proceeding.getName())
					.withStarted(proceeding.getStarted()))
				.toList())
			.withEmployeeSize(toNamedCode(profile.getEmployeeSizeCode(), profile.getEmployeeSizeName()))
			.withRevenueSize(toNamedCode(profile.getRevenueSizeCode(), profile.getRevenueSizeName()))
			.withRevenueYear(profile.getRevenueYear())
			.withWorkplaceCount(profile.getWorkplaceCount())
			.withBusinessDescription(profile.getBusinessDescription())
			.withEmail(profile.getEmail())
			.withPhoneNumber(profile.getPhoneNumber())
			.withSniCodes(sniCodes.stream()
				.map(sniCode -> SniCode.create()
					.withCode(sniCode.code())
					.withName(sniCode.name()))
				.toList())
			.withFetched(profile.getFetched());
	}

	/**
	 * @param  workplace the workplace
	 * @param  addresses the workplace's addresses, in the order they are shown
	 * @param  sniCodes  the workplace's SNI codes, in LegalEntity's order
	 * @return           the workplace
	 */
	public static Workplace toWorkplace(final EnterpriseWorkplaceEntity workplace, final List<Address> addresses, final Collection<EnterpriseWorkplaceSniCodeEntity> sniCodes) {
		return Workplace.create()
			.withCfarNumber(workplace.getCfarNumber())
			.withName(workplace.getName())
			.withMainWorkplace(workplace.isMainWorkplace())
			.withAddresses(addresses)
			.withPhoneNumber(workplace.getPhoneNumber())
			.withEmployeeSize(toNamedCode(workplace.getEmployeeSizeCode(), workplace.getEmployeeSizeName()))
			.withSniCodes(sniCodes.stream()
				.map(sniCode -> SniCode.create()
					.withCode(sniCode.getSniCode())
					.withName(sniCode.getName()))
				.toList());
	}

	/**
	 * @param  code the code, or null
	 * @param  name the code's name, or null
	 * @return      the code with its name, or null when both are null
	 */
	private static NamedCode toNamedCode(final String code, final String name) {
		if (code == null && name == null) {
			return null;
		}
		return NamedCode.create()
			.withCode(code)
			.withName(name);
	}
}
