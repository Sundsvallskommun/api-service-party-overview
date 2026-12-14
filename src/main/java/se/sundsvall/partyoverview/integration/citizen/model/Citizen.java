package se.sundsvall.partyoverview.integration.citizen.model;

import java.util.List;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;

/**
 * A person from Citizen, with the protection status from the population register.
 *
 * @param partyId         the person's partyId, Citizen's {@code personId}, in lower case
 * @param protectionLevel {@code NONE}, {@code SECRECY_MARKING} or {@code PROTECTED_REGISTRATION}, by
 *                        {@code protectedNR} and {@code classified}
 * @param classified      Citizen's {@code classified}, trimmed, or null when it is empty
 * @param protectedNr     Citizen's {@code protectedNR}, trimmed, or null when it is empty
 * @param name            the given name and the last name, or null when both are empty
 * @param addresses       the separate address, or else the population registration address, when Citizen has one that
 *                        is not empty
 */
public record Citizen(String partyId, ProtectionLevel protectionLevel, String classified, String protectedNr, String name, List<AddressEmbeddable> addresses) {

	public Citizen {
		addresses = List.copyOf(addresses);
	}
}
