package se.sundsvall.partyoverview.integration.util;

import java.time.LocalDate;
import java.util.regex.Pattern;
import se.sundsvall.dept44.common.validators.annotation.impl.ValidOrganizationNumberConstraintValidator;
import se.sundsvall.dept44.common.validators.annotation.impl.ValidPersonalNumberConstraintValidator;
import se.sundsvall.partyoverview.integration.db.model.PartyType;

import static java.util.Objects.requireNonNull;

/**
 * The format of a legalId, a personal identity number or an organization number, written without a hyphen.
 * <ul>
 * <li>{@code PRIVATE}: a personal identity number with 12 digits, {@code YYYYMMDDNNNN}, as dept44's
 * {@code ValidPersonalNumber}.</li>
 * <li>{@code ENTERPRISE}: an organization number with 10 digits, as dept44's {@code ValidOrganizationNumber}, or, for a
 * sole trader, the owner's personal identity number with 10 or 12 digits.</li>
 * </ul>
 * The check digit, the last digit, must be right by the Luhn algorithm on the last ten digits. None of the methods
 * puts the number in an exception message.
 */
public final class LegalIdUtil {

	private static final ValidPersonalNumberConstraintValidator PERSONAL_IDENTITY_NUMBER = new ValidPersonalNumberConstraintValidator();
	private static final Pattern TEN_DIGIT_PERSONAL_IDENTITY_NUMBER = Pattern.compile("\\d{2}[01]\\d{7}");
	private static final ValidOrganizationNumberConstraintValidator ORGANIZATION_NUMBER = new ValidOrganizationNumberConstraintValidator();
	private static final int COORDINATION_NUMBER_DAY_OFFSET = 60;

	private LegalIdUtil() {}

	/**
	 * @param  partyType the party type, which decides the format
	 * @param  legalId   the number, or null
	 * @return           true if the number has the format of the party type and a right check digit
	 */
	public static boolean isValid(final PartyType partyType, final String legalId) {
		if (partyType == null || legalId == null) {
			return false;
		}
		final var hasFormat = switch (partyType) {
			case PRIVATE -> PERSONAL_IDENTITY_NUMBER.isValid(legalId);
			case ENTERPRISE -> ORGANIZATION_NUMBER.isValid(legalId) || isPersonalIdentityNumber(legalId);
		};
		return hasFormat && hasValidCheckDigit(legalId);
	}

	/**
	 * Tells a sole trader, whose organization number is the owner's personal identity number, from other enterprises.
	 *
	 * @param  organizationNumber an organization number, or null
	 * @return                    true if it has the format of a personal identity number: 12 digits that start with
	 *                            19 or 20, or 10 digits where the third is 0 or 1. The check digit is not checked.
	 */
	public static boolean isPersonalIdentityNumber(final String organizationNumber) {
		return organizationNumber != null
			&& (PERSONAL_IDENTITY_NUMBER.isValid(organizationNumber) || TEN_DIGIT_PERSONAL_IDENTITY_NUMBER.matcher(organizationNumber).matches());
	}

	/**
	 * Gives a personal identity number its 12-digit form. A 10-digit number gets the century that makes the person
	 * younger than 100 years on the given day, which is the Swedish Tax Agency's rule for a number written with a
	 * hyphen. A person born on the given day gets the current century, and one born on the day after gets the previous
	 * one. A coordination number, whose day is 60 more than the day of birth, gets its century in the same way.
	 *
	 * @param  personalIdentityNumber   a personal identity number with 10 or 12 digits
	 * @param  today                    the day the age is counted on
	 * @return                          the number with 12 digits
	 * @throws IllegalArgumentException if the number is not a personal identity number by
	 *                                  {@link #isPersonalIdentityNumber(String)}
	 */
	public static String toTwelveDigits(final String personalIdentityNumber, final LocalDate today) {
		requireNonNull(today, "today");
		if (!isPersonalIdentityNumber(personalIdentityNumber)) {
			throw new IllegalArgumentException("Not a personal identity number");
		}
		if (personalIdentityNumber.length() == 12) {
			return personalIdentityNumber;
		}
		final var year = Integer.parseInt(personalIdentityNumber.substring(0, 2));
		final var month = Integer.parseInt(personalIdentityNumber.substring(2, 4));
		final var day = Integer.parseInt(personalIdentityNumber.substring(4, 6)) % COORDINATION_NUMBER_DAY_OFFSET;
		// Compared as numbers, so that a date that does not exist, such as 0230, still gets a century
		final var century = today.getYear() / 100;
		final var birthInCurrentCentury = ((century * 100 + year) * 100 + month) * 100 + day;
		final var todayAsNumber = (today.getYear() * 100 + today.getMonthValue()) * 100 + today.getDayOfMonth();
		final var birthCentury = birthInCurrentCentury > todayAsNumber ? century - 1 : century;
		return birthCentury + personalIdentityNumber;
	}

	/**
	 * @param  legalId a valid legalId with 10 or 12 digits
	 * @return         the last 10 digits, the form in which LegalEntity takes an organization number
	 */
	public static String toTenDigits(final String legalId) {
		return legalId.substring(legalId.length() - 10);
	}

	private static boolean hasValidCheckDigit(final String legalId) {
		final var digits = toTenDigits(legalId);
		var sum = 0;
		for (var i = 0; i < digits.length(); i++) {
			var digit = digits.charAt(i) - '0';
			if (i % 2 == 0) {
				digit *= 2;
				if (digit > 9) {
					digit -= 9;
				}
			}
			sum += digit;
		}
		return sum % 10 == 0;
	}
}
