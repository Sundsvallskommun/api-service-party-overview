package se.sundsvall.partyoverview.service.model;

import java.time.OffsetDateTime;
import se.sundsvall.partyoverview.integration.citizen.model.Citizen;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;

import static java.time.temporal.ChronoUnit.MICROS;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;

/**
 * Citizen's answer about a person's protection, as it is written in the person's row in {@code registry_person}.
 *
 * @param protection  the population register's level: {@code NONE}, {@code SECRECY_MARKING} or
 *                    {@code PROTECTED_REGISTRATION}, or {@code UNKNOWN} when Citizen has no record for the person
 * @param classified  Citizen's {@code classified}, or null
 * @param protectedNr Citizen's {@code protectedNR}, or null
 * @param checked     when the call to Citizen started, which decides whether the answer is newer than the stored one.
 *                    It is kept to microseconds, as the column stores it, so that an answer from a call that started at
 *                    the same time as the stored one's is not taken for newer.
 */
public record RegistryAnswer(ProtectionLevel protection, String classified, String protectedNr, OffsetDateTime checked) {

	public RegistryAnswer {
		checked = checked.truncatedTo(MICROS);
	}

	/**
	 * @param  citizen the person from Citizen
	 * @param  checked when the call started
	 * @return         the answer with the person's level and flags
	 */
	public static RegistryAnswer of(final Citizen citizen, final OffsetDateTime checked) {
		return new RegistryAnswer(citizen.protectionLevel(), citizen.classified(), citizen.protectedNr(), checked);
	}

	/**
	 * @param  checked when the call started
	 * @return         the answer when Citizen has no record for the person: an unknown status, without flags
	 */
	public static RegistryAnswer noRecord(final OffsetDateTime checked) {
		return new RegistryAnswer(UNKNOWN, null, null, checked);
	}
}
