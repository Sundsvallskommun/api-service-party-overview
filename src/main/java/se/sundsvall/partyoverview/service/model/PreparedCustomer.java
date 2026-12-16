package se.sundsvall.partyoverview.service.model;

import java.util.Map;
import se.sundsvall.partyoverview.integration.db.model.PartyType;

/**
 * The customer of a write over REST, with what Citizen and LegalEntity answered before the transaction.
 *
 * @param municipalityId  the municipality
 * @param partyId         the customer's partyId
 * @param partyType       the customer's party type
 * @param party           Citizen's or LegalEntity's answer, or null when the customer existed and nothing was looked up
 * @param newCustomer     how the customer is created when it is still missing, or null when it existed
 * @param registryAnswers Citizen's answers for the persons that the new customer points at, by partyId
 */
public record PreparedCustomer(String municipalityId, String partyId, PartyType partyType, ResolvedParty party, NewCustomer newCustomer,
	Map<String, RegistryAnswer> registryAnswers) {

	public PreparedCustomer {
		registryAnswers = Map.copyOf(registryAnswers);
	}

	/**
	 * @param  municipalityId the municipality
	 * @param  partyId        the customer's partyId
	 * @param  partyType      the customer's party type
	 * @return                a customer that existed, without answers
	 */
	public static PreparedCustomer existing(final String municipalityId, final String partyId, final PartyType partyType) {
		return new PreparedCustomer(municipalityId, partyId, partyType, null, null, Map.of());
	}
}
