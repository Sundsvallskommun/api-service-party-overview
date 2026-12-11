package se.sundsvall.partyoverview.service.model;

import java.time.OffsetDateTime;

/**
 * Something that happened in a change of an object, from the message's {@code activities[]}. It is written as history
 * on the object's engagements.
 *
 * @param type            the type, e.g. {@code STATUS_CHANGED}
 * @param description     a short text without personal data, or null
 * @param performedByType the type of the one who made the change, e.g. {@code AD_ACCOUNT}, or null
 * @param performedBy     the one who made the change, or null
 * @param occurred        when it happened
 */
public record Activity(String type, String description, String performedByType, String performedBy, OffsetDateTime occurred) {
}
