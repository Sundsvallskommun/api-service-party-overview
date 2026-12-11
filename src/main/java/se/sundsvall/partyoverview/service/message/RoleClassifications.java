package se.sundsvall.partyoverview.service.message;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import se.sundsvall.partyoverview.integration.db.model.PartyRoleEntity;
import se.sundsvall.partyoverview.integration.db.model.RoleClassification;

import static java.util.Objects.requireNonNullElse;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.UNCLASSIFIED;

/**
 * A source's classification of its role codes in a municipality, from {@code party_role}. A role is looked up with
 * the object's namespace first and then without namespace. Neither the namespace nor the role is compared with regard
 * to case, as in the table's unique key. A row with {@code UNCLASSIFIED} counts as missing.
 */
final class RoleClassifications {

	private final Map<Key, RoleClassification> classifications = new HashMap<>();

	private RoleClassifications(final List<PartyRoleEntity> rows) {
		rows.stream()
			.filter(row -> row.getClassification() != UNCLASSIFIED)
			.forEach(row -> classifications.put(Key.of(row.getNamespace(), row.getRole()), row.getClassification()));
	}

	/**
	 * @param  rows the source's rows in {@code party_role} for the municipality
	 * @return      the classifications
	 */
	static RoleClassifications of(final List<PartyRoleEntity> rows) {
		return new RoleClassifications(rows);
	}

	/**
	 * @param  namespace the object's namespace, or null
	 * @param  role      the role code, trimmed
	 * @return           the classification for the namespace, or else the one without namespace, or empty when the role
	 *                   has neither
	 */
	Optional<RoleClassification> classify(final String namespace, final String role) {
		return Optional.ofNullable(namespace)
			.map(value -> classifications.get(Key.of(value, role)))
			.or(() -> Optional.ofNullable(classifications.get(Key.of(null, role))));
	}

	private record Key(String namespace, String role) {

		private static Key of(final String namespace, final String role) {
			return new Key(requireNonNullElse(namespace, "").toLowerCase(Locale.ROOT), role.toLowerCase(Locale.ROOT));
		}
	}
}
