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
	 * @param  citizen the person from Citizen, or null when Citizen has no record for the person
	 * @param  checked when the call started
	 * @return         the answer with the person's level and flags, or an unknown status without flags when there is no
	 *                 record
	 */
	public static RegistryAnswer of(final Citizen citizen, final OffsetDateTime checked) {
		return citizen == null
			? new RegistryAnswer(UNKNOWN, null, null, checked)
			: new RegistryAnswer(citizen.protectionLevel(), citizen.classified(), citizen.protectedNr(), checked);
	}
}
