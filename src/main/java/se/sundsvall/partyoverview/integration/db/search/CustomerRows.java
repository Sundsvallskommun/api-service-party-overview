package se.sundsvall.partyoverview.integration.db.search;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ChannelEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ContactType;

/**
 * The rows of a customer that its {@link CustomerDocument} is built from.
 *
 * @param addresses   the customer's addresses
 * @param contacts    the customer's contact rows, also those of its engagements
 * @param engagements the customer's engagements
 * @param notes       the customer's notes
 * @param profile     the company's profile, empty for a customer without one
 */
record CustomerRows(List<AddressEmbeddable> addresses, List<Contact> contacts, List<Engagement> engagements, List<Note> notes, Optional<Profile> profile) {

	/**
	 * The order of a contact row's group, in which the rows take their places within the cap.
	 */
	enum Group {
		/** The customer's own contact details, without an engagement. */
		OWN,
		/** A contact person without an engagement: an officer or a contact person from REST. */
		CONTACT_PERSON,
		/** A contact row of an engagement. */
		ENGAGEMENT
	}

	/**
	 * A contact row.
	 *
	 * @param id           the row's id
	 * @param engagementId the engagement's id, or null for a row without an engagement
	 * @param namespace    the row's namespace, or null
	 * @param contactType  whether the row is the customer's own contact details or a contact person
	 * @param name         the contact person's name
	 * @param address      the contact person's address, or null
	 * @param channels     the row's channels
	 * @param changed      when the row was last changed, or created if it has not been changed
	 */
	record Contact(String id, String engagementId, String namespace, ContactType contactType, String name, AddressEmbeddable address, List<ChannelEmbeddable> channels,
		OffsetDateTime changed) {

		Group group() {
			if (engagementId != null) {
				return Group.ENGAGEMENT;
			}
			return contactType == ContactType.CUSTOMER ? Group.OWN : Group.CONTACT_PERSON;
		}
	}

	/**
	 * An engagement.
	 *
	 * @param id             the engagement's id
	 * @param namespace      the engagement's namespace, or null
	 * @param title          the title
	 * @param category       the category
	 * @param reference      the reference
	 * @param objectId       the object's id in the source
	 * @param sourceModified when the source last changed the object
	 */
	record Engagement(String id, String namespace, String title, String category, String reference, String objectId, OffsetDateTime sourceModified) {
	}

	/**
	 * A note.
	 *
	 * @param id        the note's id
	 * @param namespace the note's namespace, or null
	 * @param subject   the subject
	 * @param body      the body
	 * @param created   when the note was created
	 */
	record Note(String id, String namespace, String subject, String body, OffsetDateTime created) {
	}

	/**
	 * A company's profile.
	 *
	 * @param businessDescription the business description
	 * @param phoneNumber         the company's phone number
	 * @param sniNames            the names of the company's SNI codes, its main business first
	 * @param workplaces          the workplaces
	 */
	record Profile(String businessDescription, String phoneNumber, List<String> sniNames, List<Workplace> workplaces) {
	}

	/**
	 * A workplace of a company.
	 *
	 * @param name             the name
	 * @param main             whether it is the main workplace
	 * @param employeeSizeCode the size class of its employees, compared as a number
	 * @param ordinal          its place in LegalEntity's order
	 * @param phoneNumber      the phone number
	 * @param addresses        the addresses
	 */
	record Workplace(String name, boolean main, String employeeSizeCode, int ordinal, String phoneNumber, List<AddressEmbeddable> addresses) {
	}
}
