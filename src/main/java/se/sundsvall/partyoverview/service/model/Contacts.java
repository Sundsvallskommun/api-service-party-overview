package se.sundsvall.partyoverview.service.model;

import java.util.List;
import se.sundsvall.partyoverview.api.model.ContactChannel;
import se.sundsvall.partyoverview.api.model.ContactPerson;

/**
 * The contact details of a customer, or of a customer in an engagement.
 *
 * @param contactChannels the customer's own channels, each once
 * @param contactPersons  the contact persons, each with its protection
 */
public record Contacts(List<ContactChannel> contactChannels, List<ContactPerson> contactPersons) {

	/**
	 * @return contact details without channels and contact persons
	 */
	public static Contacts none() {
		return new Contacts(List.of(), List.of());
	}
}
