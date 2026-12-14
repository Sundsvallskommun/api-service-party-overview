package se.sundsvall.partyoverview.service.message;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.apache.commons.lang3.ObjectUtils;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.RoleClassification;
import se.sundsvall.partyoverview.service.model.PartyChange;

import static java.util.Comparator.naturalOrder;
import static se.sundsvall.partyoverview.integration.db.model.ObjectType.CUSTOMER;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.CONTACT_PERSON;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.IGNORED;

/**
 * Classifies the parties of an object by their roles and the source's classification of them in {@code party_role}.
 * <p>
 * A party without roles has the empty role {@code ""}. Parties with the same partyId are merged, and classified on
 * their roles together. The first rule that matches applies:
 * <ol>
 * <li>A role is {@code CUSTOMER}, and the party has a partyId: a customer, also when it has a contact role.</li>
 * <li>No role is {@code CUSTOMER}, a role is missing, and the party has a partyId: the party keeps its engagement in
 * the object unchanged, if it has one. Whether it has one is only known under the customers' locks.</li>
 * <li>A role is {@code CONTACT_PERSON}: a contact person in the object, when the object has a customer.</li>
 * <li>Otherwise the party is ignored.</li>
 * </ol>
 * In a {@code CUSTOMER} message, the party is the customer whatever its roles.
 */
final class PartyClassifier {

	private static final String EMPTY_ROLE = "";

	private final ObjectType objectType;
	private final String namespace;
	private final RoleClassifications roleClassifications;

	PartyClassifier(final ObjectType objectType, final String namespace, final RoleClassifications roleClassifications) {
		this.objectType = objectType;
		this.namespace = namespace;
		this.roleClassifications = roleClassifications;
	}

	/**
	 * Classifies the roles of one party, before it is merged with others.
	 *
	 * @param  roles the party's roles, trimmed
	 * @return       the classification of the roles
	 */
	RoleSummary summarize(final List<String> roles) {
		if (objectType == CUSTOMER) {
			return new RoleSummary(true, null, List.of(), false);
		}
		var customer = false;
		String contactRole = null;
		final var missingRoles = new ArrayList<String>();
		var ignoredOnly = true;
		for (final var role : roles.isEmpty() ? List.of(EMPTY_ROLE) : roles) {
			final var classification = roleClassifications.classify(namespace, role);
			if (classification.isEmpty()) {
				missingRoles.add(role);
				ignoredOnly = false;
				continue;
			}
			final var value = classification.get();
			customer |= value == RoleClassification.CUSTOMER;
			if (value == CONTACT_PERSON && contactRole == null) {
				contactRole = role;
			}
			ignoredOnly &= value == IGNORED;
		}
		return new RoleSummary(customer, contactRole, List.copyOf(missingRoles), ignoredOnly);
	}

	/**
	 * The roles that the source has not classified, in the order they occur, each once regardless of case.
	 *
	 * @param  parties the object's parties
	 * @return         the missing roles, empty for a {@code CUSTOMER} message, whose roles are not used
	 */
	List<String> missingRoles(final Collection<PartyChange> parties) {
		final var missing = new LinkedHashMap<String, String>();
		parties.stream()
			.flatMap(party -> summarize(party.roles()).missingRoles().stream())
			.forEach(role -> missing.putIfAbsent(role.toLowerCase(Locale.ROOT), role));
		return List.copyOf(missing.values());
	}

	/**
	 * Merges the parties with the same partyId, and classifies them. A party whose legalId could not be mapped is to be
	 * left out by the caller.
	 *
	 * @param  parties the object's parties, with the partyIds that the legalIds were mapped to
	 * @return         the customers, the contact persons and the parties that keep an engagement they have
	 */
	ClassifiedParties classify(final List<PartyChange> parties) {
		final var customers = new ArrayList<PartyChange>();
		final var contactPersons = new ArrayList<ContactCandidate>();
		final var retainablePartyIds = new LinkedHashSet<String>();
		for (final var party : merge(parties)) {
			final var summary = summarize(party.roles());
			final var hasPartyId = party.partyId() != null;
			if (summary.customer() && hasPartyId) {
				customers.add(party);
				continue;
			}
			final var retainable = hasPartyId && !summary.missingRoles().isEmpty();
			if (retainable) {
				retainablePartyIds.add(party.partyId());
			}
			if (summary.contactRole() != null) {
				contactPersons.add(new ContactCandidate(party, summary.contactRole()));
			}
		}
		return new ClassifiedParties(customers, customers.isEmpty() ? List.of() : contactPersons, retainablePartyIds);
	}

	/**
	 * Merges the parties with the same partyId into the first of them: their roles, addresses and channels are joined,
	 * the first name, party type and legalId are kept, and the highest protection applies. A party without partyId is
	 * kept as it is.
	 */
	static List<PartyChange> merge(final List<PartyChange> parties) {
		final var merged = new LinkedHashMap<Object, PartyChange>();
		for (final var party : parties) {
			final Object key = party.partyId() != null ? party.partyId() : new Object();
			merged.merge(key, party, PartyClassifier::merge);
		}
		return List.copyOf(merged.values());
	}

	private static PartyChange merge(final PartyChange first, final PartyChange second) {
		return new PartyChange(
			first.partyId(),
			ObjectUtils.firstNonNull(first.legalId(), second.legalId()),
			ObjectUtils.firstNonNull(first.partyType(), second.partyType()),
			Stream.concat(first.roles().stream(), second.roles().stream()).toList(),
			ObjectUtils.firstNonNull(first.name(), second.name()),
			distinct(first.addresses(), second.addresses()),
			distinct(first.channels(), second.channels()),
			Stream.of(first.protection(), second.protection()).filter(Objects::nonNull).max(naturalOrder()).orElse(null));
	}

	private static <T> List<T> distinct(final List<T> first, final List<T> second) {
		return Stream.concat(first.stream(), second.stream()).distinct().toList();
	}

	/**
	 * The classification of a party's roles.
	 *
	 * @param customer     true if a role is {@code CUSTOMER}
	 * @param contactRole  the first role that is {@code CONTACT_PERSON}, or null
	 * @param missingRoles the roles that the source has not classified
	 * @param ignoredOnly  true if every role is {@code IGNORED}, so that the party's legalId is not mapped
	 */
	record RoleSummary(boolean customer, String contactRole, List<String> missingRoles, boolean ignoredOnly) {
	}

	/**
	 * A party that the roles make a contact person, unless it keeps an engagement in the object.
	 *
	 * @param party the merged party
	 * @param role  the role that made it a contact person
	 */
	record ContactCandidate(PartyChange party, String role) {
	}

	/**
	 * The classified parties of an object, each party once.
	 *
	 * @param customers          the customers, which all have a partyId
	 * @param contactPersons     the contact persons, also those that may keep an engagement in the object, and none when
	 *                           there is no customer
	 * @param retainablePartyIds the parties with a role that is missing in {@code party_role}, which keep their engagement
	 *                           in the object if they have one
	 */
	record ClassifiedParties(List<PartyChange> customers, List<ContactCandidate> contactPersons, Set<String> retainablePartyIds) {

		ClassifiedParties {
			customers = List.copyOf(customers);
			contactPersons = List.copyOf(contactPersons);
			retainablePartyIds = Set.copyOf(retainablePartyIds);
		}
	}
}
