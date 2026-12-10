package se.sundsvall.partyoverview.integration.legalentity;

import generated.se.sundsvall.legalentity.AnnualRevenue;
import generated.se.sundsvall.legalentity.EmployeeSize;
import generated.se.sundsvall.legalentity.LEAddress;
import generated.se.sundsvall.legalentity.LEPostAddress;
import generated.se.sundsvall.legalentity.LegalEntity2;
import generated.se.sundsvall.legalentity.LegalForm;
import generated.se.sundsvall.legalentity.LiquidationOrRestructuring;
import generated.se.sundsvall.legalentity.OrganizationEngagement;
import generated.se.sundsvall.legalentity.OrganizationEngagementRelation;
import generated.se.sundsvall.legalentity.OrganizationEngagements;
import generated.se.sundsvall.legalentity.OrganizationIdentity;
import generated.se.sundsvall.legalentity.Sni;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.commons.lang3.StringUtils;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.legalentity.model.EnterpriseProfile;
import se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity;
import se.sundsvall.partyoverview.integration.legalentity.model.Officer;
import se.sundsvall.partyoverview.integration.legalentity.model.Proceeding;
import se.sundsvall.partyoverview.integration.legalentity.model.SniCode;
import se.sundsvall.partyoverview.integration.legalentity.model.Workplace;

import static java.util.Objects.requireNonNullElse;
import static org.apache.commons.lang3.StringUtils.trimToNull;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POSTAL_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.VISITING_ADDRESS;

/**
 * Maps LegalEntity's answers. Empty strings and values with only whitespace become null, and other values are trimmed.
 * {@code officers} and {@code fullSignatureDescription}, free texts with names and personal identity numbers, are never
 * read. Nothing from the answers is logged.
 */
final class LegalEntityMapper {

	private static final String SNI_CODE_SEPARATORS = "[.\\s\\p{Z}]";

	private LegalEntityMapper() {}

	/**
	 * @param  partyId     the company's partyId
	 * @param  legalEntity LegalEntity's company
	 * @return             the company with its name, addresses, organization number and profile
	 */
	static LegalEntity toLegalEntity(final String partyId, final LegalEntity2 legalEntity) {
		return new LegalEntity(partyId,
			trimToNull(legalEntity.getOrganizationNumber()),
			trimToNull(legalEntity.getName()),
			toAddresses(legalEntity.getPostAddress(), legalEntity.getAddress()),
			toProfile(legalEntity));
	}

	private static EnterpriseProfile toProfile(final LegalEntity2 legalEntity) {
		final var legalForm = legalEntity.getLegalForm();
		final var employeeSize = legalEntity.getEmployeeSize();
		final var annualRevenue = legalEntity.getAnnualRevenue();
		return new EnterpriseProfile(
			trimmed(legalForm, LegalForm::getLegalFormId),
			trimmed(legalForm, LegalForm::getName),
			trimToNull(legalEntity.getForm()),
			trimToNull(legalEntity.getCountyMunicipalityCode()),
			trimToNull(legalEntity.getMunicipality()),
			legalEntity.getRegisterDate(),
			legalEntity.getUnRegisterDate(),
			trimToNull(legalEntity.getUnRegisterReasonCode()),
			trimToNull(legalEntity.getUnRegisterReason()),
			trimmed(employeeSize, EmployeeSize::getEmployeeSizeId),
			trimmed(employeeSize, EmployeeSize::getName),
			trimmed(annualRevenue, AnnualRevenue::getAnnualRevenueId),
			trimmed(annualRevenue, AnnualRevenue::getName),
			legalEntity.getRevenueYear(),
			legalEntity.getTotalWorkplaces(),
			trimToNull(legalEntity.getBusinessDescription()),
			trimToNull(legalEntity.geteMail()),
			trimToNull(legalEntity.getPhoneNumber()),
			elements(legalEntity.getLiquidationOrRestructuring()).map(LegalEntityMapper::toProceeding).flatMap(Optional::stream).toList(),
			elements(legalEntity.getWorkplaces()).map(LegalEntityMapper::toWorkplace).toList());
	}

	/**
	 * {@code postAddress} becomes a {@code POSTAL_ADDRESS}, with {@code address1} and {@code address2} as the street,
	 * separated by a comma. {@code address} becomes a {@code VISITING_ADDRESS}, with {@code addressArea} and
	 * {@code adressNumber} as the street, separated by a space. A part that is missing is left out of the street, and an
	 * address whose fields are all empty is left out.
	 */
	private static List<AddressEmbeddable> toAddresses(final LEPostAddress postAddress, final LEAddress address) {
		final var postal = Optional.ofNullable(postAddress)
			.map(value -> AddressEmbeddable.create()
				.withAddressType(POSTAL_ADDRESS)
				.withCareOf(trimToNull(value.getCoAdress()))
				.withStreet(join(", ", value.getAddress1(), value.getAddress2()))
				.withPostalCode(trimToNull(value.getPostalCode()))
				.withCity(trimToNull(value.getCity()))
				.withCountry(trimToNull(value.getCountry())));
		final var visiting = Optional.ofNullable(address)
			.map(value -> AddressEmbeddable.create()
				.withAddressType(VISITING_ADDRESS)
				.withStreet(join(" ", value.getAddressArea(), value.getAdressNumber()))
				.withPostalCode(trimToNull(value.getPostalCode()))
				.withCity(trimToNull(value.getCity())));
		return Stream.of(postal, visiting)
			.flatMap(Optional::stream)
			.filter(LegalEntityMapper::hasAnyField)
			.toList();
	}

	private static boolean hasAnyField(final AddressEmbeddable address) {
		return Stream.of(address.getCareOf(), address.getStreet(), address.getPostalCode(), address.getCity(), address.getCountry()).anyMatch(Objects::nonNull);
	}

	/**
	 * An element without a name and a number is left out.
	 *
	 * @param  engagements the answer of LegalEntity's engagements call
	 * @return             the officers, in LegalEntity's order
	 */
	static List<Officer> toOfficers(final OrganizationEngagements engagements) {
		return elements(engagements.getEngagements())
			.map(LegalEntityMapper::toOfficer)
			.filter(officer -> officer.name() != null || officer.identityCode() != null)
			.toList();
	}

	private static Officer toOfficer(final OrganizationEngagement engagement) {
		final var identity = engagement.getIdentity();
		return new Officer(
			trimToNull(engagement.getName()),
			join(", ", elements(engagement.getRelations()).map(OrganizationEngagementRelation::getDescription).toArray(String[]::new)),
			trimmed(identity, OrganizationIdentity::getCode),
			trimmed(identity, OrganizationIdentity::getType));
	}

	private static Workplace toWorkplace(final generated.se.sundsvall.legalentity.Workplace workplace) {
		final var employeeSize = workplace.getEmployeeSize();
		return new Workplace(
			trimToNull(workplace.getCfarNumber()),
			trimToNull(workplace.getName()),
			Boolean.TRUE.equals(workplace.getMainWorkplace()),
			toAddresses(workplace.getPostAddress(), workplace.getAddress()),
			trimToNull(workplace.getPhoneNumber()),
			trimmed(employeeSize, EmployeeSize::getEmployeeSizeId),
			trimmed(employeeSize, EmployeeSize::getName),
			elements(workplace.getSniCodes()).map(LegalEntityMapper::toSniCode).flatMap(Optional::stream).toList());
	}

	/**
	 * A code is stored without dots and whitespace, so that {@code 62.010} and {@code 62010} are the same code. An empty
	 * code, which LegalEntity gives first for each workplace, is left out.
	 */
	private static Optional<SniCode> toSniCode(final Sni sni) {
		return Optional.ofNullable(sni.getSniId())
			.map(code -> code.replaceAll(SNI_CODE_SEPARATORS, ""))
			.filter(code -> !code.isEmpty())
			.map(code -> new SniCode(code, trimToNull(sni.getName())));
	}

	private static Optional<Proceeding> toProceeding(final LiquidationOrRestructuring proceeding) {
		final var mapped = new Proceeding(trimToNull(proceeding.getCode()), trimToNull(proceeding.getName()), proceeding.getFromDate());
		return Stream.of(mapped.code(), mapped.name(), mapped.started()).allMatch(Objects::isNull) ? Optional.empty() : Optional.of(mapped);
	}

	private static <T> String trimmed(final T value, final Function<T, String> field) {
		return value == null ? null : trimToNull(field.apply(value));
	}

	private static String join(final String separator, final String... parts) {
		return trimToNull(Stream.of(parts)
			.map(StringUtils::trimToNull)
			.filter(Objects::nonNull)
			.collect(Collectors.joining(separator)));
	}

	private static <T> Stream<T> elements(final List<T> list) {
		return requireNonNullElse(list, List.<T>of()).stream().filter(Objects::nonNull);
	}
}
