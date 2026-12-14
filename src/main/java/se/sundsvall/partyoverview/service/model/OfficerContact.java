package se.sundsvall.partyoverview.service.model;

/**
 * One of a company's officers, with its number looked up, as it becomes a contact person on the company. The number is
 * not kept.
 *
 * @param name       the name, or null
 * @param function   the officer's functions, separated by commas, or null
 * @param partyId    the officer's partyId, or null when the number does not exist or its type is unknown
 * @param protection where the officer's protection comes from
 */
public record OfficerContact(String name, String function, String partyId, ContactProtection protection) {
}
