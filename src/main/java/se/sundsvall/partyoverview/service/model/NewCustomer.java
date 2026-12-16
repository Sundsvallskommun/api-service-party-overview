package se.sundsvall.partyoverview.service.model;

/**
 * How a customer that did not exist when its write was prepared is created.
 *
 * @param registryPartyId      the person whose protection is fetched from the population register: the customer itself
 *                             for a person, the owner for a sole trader, and null for another company
 * @param registryPartyUnknown true if it could not be told whether a company is a sole trader, or who owns it
 * @param profile              the company's profile, or null for a person and when LegalEntity did not answer
 */
public record NewCustomer(String registryPartyId, boolean registryPartyUnknown, FetchedProfile profile) {
}
