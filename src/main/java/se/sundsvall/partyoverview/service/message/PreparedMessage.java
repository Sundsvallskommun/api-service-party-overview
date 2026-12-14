package se.sundsvall.partyoverview.service.message;

import java.util.List;
import java.util.Map;
import java.util.Set;
import se.sundsvall.partyoverview.service.model.ContactProtection;
import se.sundsvall.partyoverview.service.model.FetchedProfile;
import se.sundsvall.partyoverview.service.model.ObjectChange;
import se.sundsvall.partyoverview.service.model.PartyChange;
import se.sundsvall.partyoverview.service.model.RegistryAnswer;

/**
 * A message with everything that Citizen and LegalEntity answered about its parties, ready to be written.
 *
 * @param change             the message's change
 * @param customers          the customer parties, each once
 * @param contactPersons     the contact persons, each once, also those that may keep an engagement in the object, and
 *                           none when the object has no customer
 * @param retainablePartyIds the parties with a role that is missing in {@code party_role}, which keep their engagement
 *                           in the object if they have one
 * @param registryAnswers    Citizen's answers for the persons that were missing in {@code registry_person} or had
 *                           {@code UNKNOWN}, by partyId. A person that Citizen did not answer for is missing.
 */
record PreparedMessage(ObjectChange change, List<CustomerParty> customers, List<ContactPerson> contactPersons, Set<String> retainablePartyIds,
	Map<String, RegistryAnswer> registryAnswers) {

	PreparedMessage {
		customers = List.copyOf(customers);
		contactPersons = List.copyOf(contactPersons);
		retainablePartyIds = Set.copyOf(retainablePartyIds);
		registryAnswers = Map.copyOf(registryAnswers);
	}

	/**
	 * @param  change the change of a message that has no parties to apply, such as a {@code DELETE}
	 * @return        the message without parties
	 */
	static PreparedMessage withoutParties(final ObjectChange change) {
		return new PreparedMessage(change, List.of(), List.of(), Set.of(), Map.of());
	}

	/**
	 * @param  change   the change of a {@code CUSTOMER DELETE}
	 * @param  customer the message's party, with its partyId
	 * @return          the message with the customer as its only party, which creates no customer and needs no answers
	 */
	static PreparedMessage customerDelete(final ObjectChange change, final PartyChange customer) {
		return new PreparedMessage(change, List.of(new CustomerParty(customer, null)), List.of(), Set.of(), Map.of());
	}

	/**
	 * A customer party.
	 *
	 * @param party       the party, with a partyId
	 * @param newCustomer how the customer is created, or null when it existed when the message was prepared
	 */
	record CustomerParty(PartyChange party, NewCustomer newCustomer) {
	}

	/**
	 * How a customer that did not exist when the message was prepared is created.
	 *
	 * @param registryPartyId      the person whose protection is fetched from the population register: the customer
	 *                             itself for a person, the owner for a sole trader, and null for another company
	 * @param registryPartyUnknown true if it could not be told whether a company is a sole trader, or who owns it
	 * @param profile              the company's profile, or null for a person and when LegalEntity did not answer
	 */
	record NewCustomer(String registryPartyId, boolean registryPartyUnknown, FetchedProfile profile) {
	}

	/**
	 * A contact person.
	 *
	 * @param party      the party, with a partyId when it is known
	 * @param role       the role that made the party a contact person
	 * @param protection where the contact person's protection comes from
	 */
	record ContactPerson(PartyChange party, String role, ContactProtection protection) {
	}
}
