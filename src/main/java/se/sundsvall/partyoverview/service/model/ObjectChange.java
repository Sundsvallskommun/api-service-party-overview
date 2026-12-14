package se.sundsvall.partyoverview.service.model;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.Operation;

/**
 * A change of an object in a source, mapped from a validated message. It holds what the service applies: the object's
 * envelope, its activities and its parties.
 *
 * @param source         the source the message came from
 * @param messageId      the message's {@code message-id}
 * @param requestId      the request-id the message was handled with, or null
 * @param operation      the operation
 * @param objectType     the object type
 * @param municipalityId the municipality
 * @param namespace      the namespace, or null when the object is global
 * @param objectId       the object's id in the source, or null for {@code CUSTOMER}
 * @param version        the object's version in the source
 * @param sourceModified when the object was last changed in the source, or null for a {@code DELETE}
 * @param reference      the display id, or null
 * @param title          the title, or null
 * @param category       the type or classification in the source, or null
 * @param status         the source's status code, or null
 * @param validFrom      the first day the object is valid, or null
 * @param validTo        the last day the object is valid, or null
 * @param sourceCreated  when the object was created in the source, or null
 * @param activities     what happened in the change
 * @param parties        the object's parties, empty for a {@code DELETE} without parties
 */
public record ObjectChange(String source, String messageId, String requestId, Operation operation, ObjectType objectType, String municipalityId, String namespace,
	String objectId, long version, OffsetDateTime sourceModified, String reference, String title, String category, String status, LocalDate validFrom,
	LocalDate validTo, OffsetDateTime sourceCreated, List<Activity> activities, List<PartyChange> parties) {

	public ObjectChange {
		activities = List.copyOf(activities);
		parties = List.copyOf(parties);
	}
}
