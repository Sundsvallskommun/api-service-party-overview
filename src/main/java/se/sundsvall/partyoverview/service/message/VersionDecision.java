package se.sundsvall.partyoverview.service.message;

import se.sundsvall.partyoverview.integration.db.model.Operation;
import se.sundsvall.partyoverview.integration.db.model.SourceObjectEntity;

import static se.sundsvall.partyoverview.integration.db.model.Operation.DELETE;

/**
 * What a message about an object does, by its operation and version and the object's row in {@code source_object}.
 * <p>
 * With {@code s} the stored version and {@code v} the message's:
 * <table>
 * <caption>The version matrix</caption>
 * <tr>
 * <th>Stored</th>
 * <th>{@code UPDATE}</th>
 * <th>{@code DELETE}</th>
 * </tr>
 * <tr>
 * <td>missing</td>
 * <td>applied, with history</td>
 * <td>a tombstone</td>
 * </tr>
 * <tr>
 * <td>active</td>
 * <td>{@code v < s} stale, {@code v = s} a correction, {@code v > s} applied with history</td>
 * <td>{@code v < s} stale, {@code v ≥ s} the engagements are removed</td>
 * </tr>
 * <tr>
 * <td>deleted</td>
 * <td>{@code v ≤ s} stale, {@code v > s} revived with history</td>
 * <td>{@code v ≤ s} stale, {@code v > s} the version is raised</td>
 * </tr>
 * </table>
 * For {@code CUSTOMER}, the object is the customer, keyed on its partyId, and each source has a row of its own. A
 * {@code DELETE} is stale only when {@code v < s}, also on a tombstone ({@link #isStaleCustomerDelete}). A
 * {@code DELETE}
 * that is not stale deletes the customer, also when its row is a tombstone, and makes every source's row for it a
 * tombstone.
 */
enum VersionDecision {

	/** The message is out of date by the matrix above, and only writes the technical log. */
	STALE,
	/** The object is updated, and the message's activities are written as history on every engagement. */
	APPLY_WITH_HISTORY,
	/** The object is updated with the same version, and the activities are only written on new engagements. */
	APPLY_AS_CORRECTION,
	/** The object's engagements are removed, and the object is marked as deleted. */
	REMOVE,
	/** The object is only marked as deleted with the message's version, since it has no engagements. */
	MARK_DELETED;

	/**
	 * @param  stored    the object's row, or null when it is missing
	 * @param  operation the message's operation
	 * @param  version   the message's version
	 * @return           what the message does
	 */
	static VersionDecision decide(final SourceObjectEntity stored, final Operation operation, final long version) {
		final var delete = operation == DELETE;
		if (stored == null) {
			return delete ? MARK_DELETED : APPLY_WITH_HISTORY;
		}
		final var storedVersion = stored.getVersion();
		if (stored.isDeleted()) {
			if (version <= storedVersion) {
				return STALE;
			}
			return delete ? MARK_DELETED : APPLY_WITH_HISTORY;
		}
		if (version < storedVersion) {
			return STALE;
		}
		if (delete) {
			return REMOVE;
		}
		return version == storedVersion ? APPLY_AS_CORRECTION : APPLY_WITH_HISTORY;
	}

	/**
	 * Another source's {@code DELETE} makes the source's row a tombstone without raising its version, so the source's own
	 * {@code DELETE} with the version of its last {@code UPDATE} is not stale on the tombstone.
	 *
	 * @param  stored  the source's row for the customer, or null when it is missing
	 * @param  version the {@code CUSTOMER DELETE}'s version
	 * @return         true when the version is lower than the row's
	 */
	static boolean isStaleCustomerDelete(final SourceObjectEntity stored, final long version) {
		return stored != null && version < stored.getVersion();
	}
}
