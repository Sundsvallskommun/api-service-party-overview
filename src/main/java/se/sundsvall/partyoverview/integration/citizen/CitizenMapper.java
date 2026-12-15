package se.sundsvall.partyoverview.integration.citizen;

import generated.se.sundsvall.citizen.CitizenAddress;
import generated.se.sundsvall.citizen.CitizenExtended;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import se.sundsvall.partyoverview.integration.citizen.model.Citizen;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.AddressType;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;

import static java.util.Objects.requireNonNullElse;
import static org.apache.commons.lang3.StringUtils.strip;
import static org.apache.commons.lang3.StringUtils.trimToNull;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POPULATION_REGISTRATION_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.SEPARATE_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.PROTECTED_REGISTRATION;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;

/**
 * Maps Citizen's answer. No value from it is logged.
 */
final class CitizenMapper {

	private static final Logger LOG = LoggerFactory.getLogger(CitizenMapper.class);

	private static final String FLAG_SET = "J";
	private static final String FLAG_NOT_SET = "N";

	private CitizenMapper() {}

	/**
	 * @param  partyId the person's partyId
	 * @param  citizen Citizen's person
	 * @return         the person, with its address from Citizen as its only address
	 */
	static Citizen toCitizen(final String partyId, final CitizenExtended citizen) {
		final var classified = trimToNull(citizen.getClassified());
		final var protectedNr = trimToNull(citizen.getProtectedNR());
		return new Citizen(
			partyId,
			toProtectionLevel(classified, protectedNr),
			classified,
			protectedNr,
			toName(citizen.getGivenname(), citizen.getLastname()),
			toCitizenAddress(citizen.getAddresses()).stream().toList());
	}

	/**
	 * @param  citizens the persons of Citizen's batch answer
	 * @return          the persons that have a personId, each with it as its partyId
	 */
	static List<Citizen> toCitizens(final List<CitizenExtended> citizens) {
		return citizens.stream()
			.filter(Objects::nonNull)
			.filter(citizen -> citizen.getPersonId() != null)
			.map(citizen -> toCitizen(citizen.getPersonId().toString(), citizen))
			.toList();
	}

	/**
	 * {@code protectedNR} is protected registration and {@code classified} a secrecy marking (decision 41). Each flag gives
	 * its level when it is {@value #FLAG_SET}, no level when it is {@value #FLAG_NOT_SET} or missing, and {@code UNKNOWN}
	 * for any other value, and the person gets the highest of the two.
	 */
	private static ProtectionLevel toProtectionLevel(final String classified, final String protectedNr) {
		final var registrationLevel = flagLevel("protectedNR", protectedNr, PROTECTED_REGISTRATION);
		final var secrecyLevel = flagLevel("classified", classified, SECRECY_MARKING);
		return registrationLevel.compareTo(secrecyLevel) >= 0 ? registrationLevel : secrecyLevel;
	}

	/**
	 * A value other than {@value #FLAG_SET} and {@value #FLAG_NOT_SET} is logged without the value, since it may tell that
	 * the person is protected. The value is kept in the person's row in {@code registry_person}.
	 */
	private static ProtectionLevel flagLevel(final String flag, final String value, final ProtectionLevel levelWhenSet) {
		if (value == null || FLAG_NOT_SET.equalsIgnoreCase(value)) {
			return NONE;
		}
		if (FLAG_SET.equalsIgnoreCase(value)) {
			return levelWhenSet;
		}
		LOG.warn("Citizen's {} has a value other than {} and {}, so the person's protection is UNKNOWN", flag, FLAG_SET, FLAG_NOT_SET);
		return UNKNOWN;
	}

	private static String toName(final String givenName, final String lastName) {
		return trimToNull(Stream.of(trimToNull(givenName), trimToNull(lastName))
			.filter(Objects::nonNull)
			.collect(Collectors.joining(" ")));
	}

	/**
	 * The first address of the type {@code SEPARATE_ADDRESS} that is not empty, or else the first of the type
	 * {@code POPULATION_REGISTRATION_ADDRESS}. Other addresses are not used.
	 */
	private static Optional<AddressEmbeddable> toCitizenAddress(final List<CitizenAddress> addresses) {
		final var candidates = requireNonNullElse(addresses, List.<CitizenAddress>of()).stream().filter(Objects::nonNull).toList();
		return firstOfType(candidates, SEPARATE_ADDRESS).or(() -> firstOfType(candidates, POPULATION_REGISTRATION_ADDRESS));
	}

	private static Optional<AddressEmbeddable> firstOfType(final List<CitizenAddress> addresses, final AddressType type) {
		return addresses.stream()
			.filter(address -> type.name().equalsIgnoreCase(strip(address.getAddressType())))
			.map(address -> AddressEmbeddable.create()
				.withAddressType(type)
				.withCareOf(trimToNull(address.getCo()))
				.withStreet(trimToNull(address.getAddress()))
				.withPostalCode(trimToNull(address.getPostalCode()))
				.withCity(trimToNull(address.getCity()))
				.withCountry(trimToNull(address.getCountry())))
			.filter(AddressEmbeddable::hasAnyField)
			.findFirst();
	}
}
