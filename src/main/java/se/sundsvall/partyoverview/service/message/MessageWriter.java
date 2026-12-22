package se.sundsvall.partyoverview.service.message;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;

import static org.springframework.transaction.annotation.Propagation.MANDATORY;
import static se.sundsvall.partyoverview.integration.db.model.Operation.DELETE;

/**
 * Writes a prepared message, in a transaction that the caller has started with READ COMMITTED. Calls no integration.
 * <p>
 * {@link ObjectMessageWriter} writes a message about an errand, an asset or a contract, and
 * {@link CustomerMessageWriter} a {@code CUSTOMER} message. Both lock the rows in {@code source_object} first, then the
 * customers, then the contact rows, and last the persons in {@code registry_person} (§3.3). Every outcome is written in
 * the technical log, which marks the customer for indexing.
 */
@Component
@Transactional(propagation = MANDATORY)
class MessageWriter {

	private final ObjectMessageWriter objectMessageWriter;
	private final CustomerMessageWriter customerMessageWriter;

	MessageWriter(final ObjectMessageWriter objectMessageWriter, final CustomerMessageWriter customerMessageWriter) {
		this.objectMessageWriter = objectMessageWriter;
		this.customerMessageWriter = customerMessageWriter;
	}

	/**
	 * Writes the message. Must be called in a transaction with READ COMMITTED, which a deadlock, a lock timeout or a
	 * duplicate key from a row that another transaction created at the same time must run again.
	 *
	 * @param prepared the message, with Citizen's and LegalEntity's answers
	 */
	public void apply(final PreparedMessage prepared) {
		final var change = prepared.change();
		if (change.objectType() != ObjectType.CUSTOMER) {
			objectMessageWriter.write(prepared);
		} else if (change.operation() == DELETE) {
			customerMessageWriter.delete(prepared);
		} else {
			customerMessageWriter.update(prepared);
		}
	}
}
