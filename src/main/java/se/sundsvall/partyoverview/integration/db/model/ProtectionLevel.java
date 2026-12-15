package se.sundsvall.partyoverview.integration.db.model;

import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import static java.util.Comparator.naturalOrder;

/**
 * Protection level of a customer or contact person. A level other than {@link #NONE} means that the details must not be
 * disclosed without an assessment, which the consumer is responsible for. The constants are declared from the lowest to
 * the highest level, which is the order that {@link #highest} compares by.
 */
public enum ProtectionLevel {

	/** No protection is known. */
	NONE,

	/**
	 * Only for contact persons, never for a customer. The protection cannot be checked, since the contact person has
	 * neither partyId nor legalId, it could not be told whether a company is a sole trader or who owns it, or an officer
	 * from LegalEntity has a number that is not found or an unknown identity type. The level is not replaced until the
	 * source writes the contact person again, or, for an officer, until the company's profile is written again.
	 */
	UNVERIFIED,

	/**
	 * The population register's status could not be fetched: Citizen did not answer, has no record of the person or gave
	 * a flag a value other than J and N, or it could not be told whether a new company customer is a sole trader or who
	 * owns it. The customer is handled as protected, and the nightly check replaces the level with the population
	 * register's. A source's {@link #SECRECY_MARKING} or {@link #PROTECTED_REGISTRATION} takes precedence.
	 */
	UNKNOWN,

	/** Secrecy marking, in the population register or stated by a source. */
	SECRECY_MARKING,

	/**
	 * Protected registration, in the population register or stated by a source. The highest level, where the real
	 * address is not in the population register.
	 */
	PROTECTED_REGISTRATION;

	/**
	 * @param  levels the levels, of which null is skipped
	 * @return        the highest of the levels, or empty when there is none
	 */
	public static Optional<ProtectionLevel> highest(final ProtectionLevel... levels) {
		return highest(Arrays.stream(levels));
	}

	/**
	 * @param  levels the levels, of which null is skipped
	 * @return        the highest of the levels, or empty when there is none
	 */
	public static Optional<ProtectionLevel> highest(final Stream<ProtectionLevel> levels) {
		return levels.filter(Objects::nonNull).max(naturalOrder());
	}
}
