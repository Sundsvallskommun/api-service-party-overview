package se.sundsvall.partyoverview.service.model;

import se.sundsvall.partyoverview.integration.db.model.LogChannel;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.Operation;

import static se.sundsvall.partyoverview.integration.db.model.LogChannel.MESSAGE;
import static se.sundsvall.partyoverview.integration.db.model.LogChannel.REST;
import static se.sundsvall.partyoverview.integration.db.model.LogChannel.SCHEDULER;

/**
 * What the rows in the technical log say about the change behind them, beside the customer and the outcome.
 *
 * @param channel       the way the change came in
 * @param messageId     the message's {@code message-id}, for the channel {@code MESSAGE}
 * @param requestId     the request-id, or null
 * @param source        the source, or null
 * @param objectType    the object type, or null
 * @param objectId      the object's id, or null
 * @param operation     the operation, or null
 * @param sourceVersion the object's version in the source, or null
 * @param performedBy   the caller, for the channel {@code REST}, or null
 */
public record LogContext(LogChannel channel, String messageId, String requestId, String source, ObjectType objectType, String objectId, Operation operation,
	Long sourceVersion, String performedBy) {

	/**
	 * @param  change the change a message gave
	 * @return        the context of the message's rows
	 */
	public static LogContext of(final ObjectChange change) {
		return new LogContext(MESSAGE, change.messageId(), change.requestId(), change.source(), change.objectType(), change.objectId(), change.operation(),
			change.version(), null);
	}

	/**
	 * @param  requestId   the request-id, or null
	 * @param  performedBy the caller, from {@code X-Sent-By}
	 * @return             the context of a change over REST, without an object
	 */
	public static LogContext rest(final String requestId, final String performedBy) {
		return new LogContext(REST, null, requestId, null, null, null, null, null, performedBy);
	}

	/**
	 * @param  requestId the request-id of the scheduled job's run, or null
	 * @return           the context of a change that a scheduled job makes, such as the nightly check
	 */
	public static LogContext scheduler(final String requestId) {
		return new LogContext(SCHEDULER, null, requestId, null, null, null, null, null, null);
	}

	/**
	 * @param  id the id of what the change is about, such as a note's id
	 * @return    the context with the id as its object's id
	 */
	public LogContext withObjectId(final String id) {
		return new LogContext(channel, messageId, requestId, source, objectType, id, operation, sourceVersion, performedBy);
	}

	/**
	 * The context of a customer that the change is not about, but whose rows the change affects, such as a customer whose
	 * protection level changes since the person it points at has changed. The row tells only how the change came in, so
	 * that the customer's log never shows another customer's object, source or caller.
	 *
	 * @return the context with only the channel, the message's id and the request-id
	 */
	public LogContext withoutObject() {
		return new LogContext(channel, messageId, requestId, null, null, null, null, null, null);
	}

	/**
	 * The context of a customer that loses a person's contact rows when the person is deleted. Like
	 * {@link #withoutObject()}, but with the rows' source.
	 *
	 * @param  contactSource the source of the contact rows
	 * @return               the context with the channel, the message's id, the request-id and the rows' source
	 */
	public LogContext forContactRemoved(final String contactSource) {
		return new LogContext(channel, messageId, requestId, contactSource, null, null, null, null, null);
	}
}
