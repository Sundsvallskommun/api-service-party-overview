package se.sundsvall.partyoverview.integration.db.search;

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
import se.sundsvall.partyoverview.integration.db.search.CustomerRows.Contact;
import se.sundsvall.partyoverview.integration.db.search.CustomerRows.Engagement;
import se.sundsvall.partyoverview.integration.db.search.CustomerRows.Group;
import se.sundsvall.partyoverview.integration.db.search.CustomerRows.Note;
import se.sundsvall.partyoverview.integration.db.search.CustomerRows.Profile;
import se.sundsvall.partyoverview.integration.db.search.CustomerRows.Workplace;
import se.sundsvall.partyoverview.integration.util.PhoneNumberUtil;

import static java.util.Comparator.comparing;
import static java.util.Comparator.naturalOrder;
import static java.util.Comparator.nullsLast;
import static java.util.Comparator.reverseOrder;
import static java.util.Locale.ROOT;
import static org.apache.commons.lang3.StringUtils.isBlank;
import static se.sundsvall.partyoverview.integration.db.model.ChannelType.PHONE;
import static se.sundsvall.partyoverview.integration.util.EmployeeSizeUtil.sizeOf;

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
		.thenComparing((final Workplace workplace) -> sizeOf(workplace.employeeSizeCode()), reverseOrder())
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
	static CustomerDocument of(final CustomerRows rows) {
		final var addresses = rows.addresses().stream().filter(Objects::nonNull).sorted(ADDRESS_ORDER).toList();
		final var workplaces = rows.profile().map(Profile::workplaces).orElse(List.of()).stream().sorted(WORKPLACE_ORDER).toList();

		final var fields = new Fields();
		addContactsAndPhones(fields, rows.contacts(), rows.profile().map(Profile::phoneNumber).orElse(null), workplaces);
		addEngagements(fields, rows.engagements());
		addNotes(fields, rows.notes());

		return new CustomerDocument(
			distinct(addresses, AddressEmbeddable::getCareOf),
			distinct(addresses, AddressEmbeddable::getStreet),
			distinct(addresses, AddressEmbeddable::getPostalCode),
			distinct(addresses, AddressEmbeddable::getCity),
			rows.profile().map(CustomerDocument::business).orElse(List.of()),
			workplaceValues(workplaces),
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

	private static void addContactsAndPhones(final Fields fields, final List<Contact> rows, final String companyPhoneNumber, final List<Workplace> workplaces) {
		final var contacts = rows.stream().sorted(CONTACT_ORDER).toList();
		contacts.stream().filter(contact -> contact.group() == Group.OWN).forEach(contact -> addContact(fields, contact));
		fields.addPhone(PHONES + GLOBAL, companyPhoneNumber);
		contacts.stream().filter(contact -> contact.group() != Group.OWN).forEach(contact -> addContact(fields, contact));
		workplaces.forEach(workplace -> fields.addPhone(PHONES + GLOBAL, workplace.phoneNumber()));
	}

	private static void addEngagements(final Fields fields, final List<Engagement> engagements) {
		final var engagementsPerField = new HashMap<String, Integer>();
		engagements.stream().sorted(ENGAGEMENT_ORDER).forEach(engagement -> {
			final var suffix = suffix(engagement.namespace());
			fields.add(REFERENCES + suffix, Integer.MAX_VALUE, engagement.reference(), engagement.objectId());
			if (engagementsPerField.merge(suffix, 1, Integer::sum) <= MAX_ENGAGEMENTS) {
				fields.add(ENGAGEMENTS + suffix, Integer.MAX_VALUE, engagement.title(), engagement.category());
			}
		});
	}

	private static void addNotes(final Fields fields, final List<Note> notes) {
		final var notesPerField = new HashMap<String, Integer>();
		notes.stream().sorted(NOTE_ORDER).forEach(note -> {
			final var suffix = suffix(note.namespace());
			if (notesPerField.merge(suffix, 1, Integer::sum) <= MAX_NOTES) {
				fields.add(NOTES + suffix, Integer.MAX_VALUE, note.subject(), note.body());
			}
		});
	}

	private static List<String> business(final Profile profile) {
		final var values = new LinkedHashSet<String>();
		profile.sniNames().forEach(name -> add(values, Integer.MAX_VALUE, name));
		add(values, Integer.MAX_VALUE, profile.businessDescription());
		return List.copyOf(values);
	}

	private static List<String> workplaceValues(final List<Workplace> workplaces) {
		final var values = new LinkedHashSet<String>();
		workplaces.forEach(workplace -> {
			add(values, MAX_CONTACT_VALUES, workplace.name());
			workplace.addresses().stream().filter(Objects::nonNull).sorted(ADDRESS_ORDER).forEach(address -> add(values, MAX_CONTACT_VALUES, text(address)));
		});
		return List.copyOf(values);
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

}
