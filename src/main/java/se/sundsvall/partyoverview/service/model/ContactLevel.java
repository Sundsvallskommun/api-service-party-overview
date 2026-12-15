package se.sundsvall.partyoverview.service.model;

import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;

/**
 * A contact person's protection as it is shown: the level worked out when the row is read, and Citizen's values from
 * the person's row in {@code registry_person}.
 *
 * @param level       the level
 * @param classified  Citizen's value of {@code classified}, or null
 * @param protectedNr Citizen's value of {@code protectedNR}, or null
 */
public record ContactLevel(ProtectionLevel level, String classified, String protectedNr) {
}
