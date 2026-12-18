package se.sundsvall.partyoverview.integration.db.search;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.SequencedSet;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ChannelEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ContactType;
import se.sundsvall.partyoverview.service.util.PhoneNumberUtil;

import static java.util.Comparator.comparing;
import static java.util.Comparator.naturalOrder;
import static java.util.Comparator.nullsLast;
import static java.util.Comparator.reverseOrder;
import static java.util.Locale.ROOT;
import static org.apache.commons.lang3.StringUtils.isBlank;
import static se.sundsvall.partyoverview.integration.db.model.ChannelType.PHONE;

/**
 * The values of a customer's search document that the entity's own columns do not give (§6.2), worked out from the
 * customer's rows without any database access.
 * <p>
 * The contacts, phones, references, engagements and notes are grouped per namespace, in {@code <prefix>_global} for
 * what has no namespace and {@code <prefix>_ns_<namespace>} with the namespace in lower case for the rest. Each field
 * holds each value once, in the order it first came. Blank values are left out, and a phone number is normalized with
 * {@link PhoneNumberUtil} and left out when it has no digits.
 *
 * @param careOf     the care of lines of the customer's addresses
 * @param street     the streets of the customer's addresses
 * @param postalCode the postal codes of the customer's addresses
 * @param city       the cities of the customer's addresses
 * @param business   the company's SNI names and business description, empty without a profile
 * @param workplaces the names and addresses of the company's workplaces, empty without a profile
 * @param fields     the values of the fields that are grouped per namespace, by field name, without empty fields
 */
record CustomerDocument(List<String> careOf, List<String> street, List<String> postalCode, List<String> city, List<String> business, List<String> workplaces,
	Map<String, List<String>> fields) {

	/** The most values in each {@code contacts_*} and {@code phones_*} field, and in {@code workplaces}. */
	static final int MAX_CONTACT_VALUES = 500;
	/** The most engagements whose title and category are in each {@code engagements_*} field. */
	static final int MAX_ENGAGEMENTS = 1_000;
	/** The most notes whose subject and body are in each {@code notes_*} field. */
	static final int MAX_NOTES = 200;

	static final String CONTACTS = "contacts_";
	static final String PHONES = "phones_";
	static final String REFERENCES = "references_";
	static final String ENGAGEMENTS = "engagements_";
	static final String NOTES = "notes_";
	static final String GLOBAL = "global";
	static final String NAMESPACE = "ns_";

	/** The namespaces that {@code @ValidNamespace} and the message contract allow, which are safe in a field name. */
	private static final Pattern VALID_NAMESPACE = Pattern.compile("[\\w-]{2,32}");
	private static final int UNKNOWN_SIZE = Integer.MIN_VALUE;

	private static final Comparator<Contact> CONTACT_ORDER = comparing(Contact::group)
		.thenComparing(Contact::changed, nullsLast(reverseOrder()))
		.thenComparing(Contact::id, nullsLast(naturalOrder()));
	private static final Comparator<ChannelEmbeddable> CHANNEL_ORDER = comparing(ChannelEmbeddable::getType, nullsLast(naturalOrder()))
		.thenComparing(ChannelEmbeddable::getValue, nullsLast(naturalOrder()));
	private static final Comparator<Engagement> ENGAGEMENT_ORDER = comparing(Engagement::sourceModified, nullsLast(reverseOrder()))
		.thenComparing(Engagement::id, nullsLast(naturalOrder()));
	private static final Comparator<Note> NOTE_ORDER = comparing(Note::created, nullsLast(reverseOrder()))
		.thenComparing(Note::id, nullsLast(naturalOrder()));
	private static final Comparator<Workplace> WORKPLACE_ORDER = comparing(Workplace::main, reverseOrder())
		.thenComparing(CustomerDocument::sizeOf, reverseOrder())
		.thenComparingInt(Workplace::ordinal);
	private static final Comparator<AddressEmbeddable> ADDRESS_ORDER = comparing(AddressEmbeddable::getAddressType, nullsLast(naturalOrder()));

	/**
	 * Works out the document's values. The contacts and phones of each field come in this order, up to
	 * {@value #MAX_CONTACT_VALUES} values: the customer's own contact rows, which have no engagement, then the company's
	 * phone number, then the contact persons without an engagement, that is the officers and the contact persons from REST,
	 * then the engagements' contact rows, and last the workplaces' phone numbers. Within each group the most recently
	 * changed row comes first. A contact person gives its name, its address and its channels, and a customer's own row
	 * its channels.
	 *
	 * @param  rows                     the customer's rows
	 * @return                          the document's values
	 * @throws IllegalArgumentException if a row has a namespace that cannot be part of a field name
	 */
	static CustomerDocument of(final Rows rows) {
		final var fields = new Fields();
		final var profile = rows.profile();

		final var contacts = rows.contacts().stream().sorted(CONTACT_ORDER).toList();
		contacts.stream().filter(contact -> contact.group() == Group.OWN).forEach(contact -> addContact(fields, contact));
		profile.map(Profile::phoneNumber).ifPresent(phone -> fields.addPhone(PHONES + GLOBAL, phone));
		contacts.stream().filter(contact -> contact.group() != Group.OWN).forEach(contact -> addContact(fields, contact));
		final var workplaces = profile.map(Profile::workplaces).orElse(List.of()).stream().sorted(WORKPLACE_ORDER).toList();
		workplaces.forEach(workplace -> fields.addPhone(PHONES + GLOBAL, workplace.phoneNumber()));

		final var engagementsPerField = new HashMap<String, Integer>();
		rows.engagements().stream().sorted(ENGAGEMENT_ORDER).forEach(engagement -> {
			final var suffix = suffix(engagement.namespace());
			fields.add(REFERENCES + suffix, Integer.MAX_VALUE, engagement.reference(), engagement.objectId());
			if (engagementsPerField.merge(suffix, 1, Integer::sum) <= MAX_ENGAGEMENTS) {
				fields.add(ENGAGEMENTS + suffix, Integer.MAX_VALUE, engagement.title(), engagement.category());
			}
		});

		final var notesPerField = new HashMap<String, Integer>();
		rows.notes().stream().sorted(NOTE_ORDER).forEach(note -> {
			final var suffix = suffix(note.namespace());
			if (notesPerField.merge(suffix, 1, Integer::sum) <= MAX_NOTES) {
				fields.add(NOTES + suffix, Integer.MAX_VALUE, note.subject(), note.body());
			}
		});

		final var business = new LinkedHashSet<String>();
		profile.ifPresent(found -> {
			found.sniNames().forEach(name -> add(business, Integer.MAX_VALUE, name));
			add(business, Integer.MAX_VALUE, found.businessDescription());
		});

		final var workplaceValues = new LinkedHashSet<String>();
		workplaces.forEach(workplace -> {
			add(workplaceValues, MAX_CONTACT_VALUES, workplace.name());
			workplace.addresses().stream().filter(Objects::nonNull).sorted(ADDRESS_ORDER).forEach(address -> add(workplaceValues, MAX_CONTACT_VALUES, text(address)));
		});

		final var addresses = rows.addresses().stream().filter(Objects::nonNull).sorted(ADDRESS_ORDER).toList();
		return new CustomerDocument(
			distinct(addresses, AddressEmbeddable::getCareOf),
			distinct(addresses, AddressEmbeddable::getStreet),
			distinct(addresses, AddressEmbeddable::getPostalCode),
			distinct(addresses, AddressEmbeddable::getCity),
			List.copyOf(business),
			List.copyOf(workplaceValues),
			fields.toMap());
	}

	/**
	 * @param  namespace                a namespace, or null for none
	 * @return                          the end of the names of the namespace's fields: {@code global} without a
	 *                                  namespace, and otherwise {@code ns_} and the namespace in lower case
	 * @throws IllegalArgumentException if the namespace cannot be part of a field name
	 */
	static String suffix(final String namespace) {
		if (namespace == null) {
			return GLOBAL;
		}
		if (!VALID_NAMESPACE.matcher(namespace).matches()) {
			throw new IllegalArgumentException("A namespace that is not 2 to 32 letters, digits, '_' or '-' cannot be part of a field name");
		}
		return NAMESPACE + namespace.toLowerCase(ROOT);
	}

	private static void addContact(final Fields fields, final Contact contact) {
		final var suffix = suffix(contact.namespace());
		if (contact.contactType() == ContactType.CONTACT_PERSON) {
			fields.add(CONTACTS + suffix, MAX_CONTACT_VALUES, contact.name());
			Optional.ofNullable(contact.address()).ifPresent(address -> fields.add(CONTACTS + suffix, MAX_CONTACT_VALUES, text(address)));
		}
		contact.channels().stream().filter(Objects::nonNull).sorted(CHANNEL_ORDER).forEach(channel -> {
			fields.add(CONTACTS + suffix, MAX_CONTACT_VALUES, channel.getValue());
			if (channel.getType() == PHONE) {
				fields.addPhone(PHONES + suffix, channel.getValue());
			}
		});
	}

	private static String text(final AddressEmbeddable address) {
		return String.join(" ", Stream.of(address.getCareOf(), address.getStreet(), address.getPostalCode(), address.getCity())
			.filter(part -> !isBlank(part))
			.map(String::strip)
			.toList());
	}

	private static List<String> distinct(final Collection<AddressEmbeddable> addresses, final Function<AddressEmbeddable, String> part) {
		final var values = new LinkedHashSet<String>();
		addresses.forEach(address -> add(values, Integer.MAX_VALUE, part.apply(address)));
		return List.copyOf(values);
	}

	private static void add(final SequencedSet<String> values, final int max, final String value) {
		if (!isBlank(value) && values.size() < max) {
			values.add(value.strip());
		}
	}

	private static int sizeOf(final Workplace workplace) {
		final var code = workplace.employeeSizeCode();
		if (isBlank(code)) {
			return UNKNOWN_SIZE;
		}
		try {
			return Integer.parseInt(code.strip());
		} catch (final NumberFormatException _) {
			return UNKNOWN_SIZE;
		}
	}

	/** The values of the fields that are grouped per namespace, in the order the fields and their values came. */
	private static final class Fields {

		private final Map<String, SequencedSet<String>> values = new LinkedHashMap<>();

		void add(final String field, final int max, final String... added) {
			final var set = values.computeIfAbsent(field, _ -> new LinkedHashSet<>());
			for (final var value : added) {
				CustomerDocument.add(set, max, value);
			}
		}

		void addPhone(final String field, final String phoneNumber) {
			if (phoneNumber != null) {
				add(field, MAX_CONTACT_VALUES, PhoneNumberUtil.normalize(phoneNumber));
			}
		}

		Map<String, List<String>> toMap() {
			final var map = new LinkedHashMap<String, List<String>>();
			values.forEach((field, set) -> {
				if (!set.isEmpty()) {
					map.put(field, List.copyOf(set));
				}
			});
			return map;
		}
	}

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
	 * The rows of a customer that its document is built from.
	 *
	 * @param addresses   the customer's addresses
	 * @param contacts    the customer's contact rows, also those of its engagements
	 * @param engagements the customer's engagements
	 * @param notes       the customer's notes
	 * @param profile     the company's profile, empty for a customer without one
	 */
	record Rows(List<AddressEmbeddable> addresses, List<Contact> contacts, List<Engagement> engagements, List<Note> notes, Optional<Profile> profile) {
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
