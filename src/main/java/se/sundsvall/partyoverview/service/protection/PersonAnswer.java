package se.sundsvall.partyoverview.service.protection;

import se.sundsvall.partyoverview.integration.citizen.model.Citizen;
import se.sundsvall.partyoverview.service.model.RegistryAnswer;

/**
 * Citizen's answer for a person in {@code registry_person}.
 *
 * @param partyId        the person's partyId
 * @param municipalityId the municipality that Citizen was called with
 * @param answer         the population register's status
 * @param citizen        the person's record, with the name and the address, or null when Citizen has none
 */
public record PersonAnswer(String partyId, String municipalityId, RegistryAnswer answer, Citizen citizen) {
}
