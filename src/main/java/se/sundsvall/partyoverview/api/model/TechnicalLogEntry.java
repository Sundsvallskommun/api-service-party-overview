package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.util.Objects;

@Schema(description = """
	A row in a party's technical log: an outcome for the customer, with the message or call behind it. A row about another \
	customer's change, such as a contact row that was removed since the person was deleted, has only the channel, the \
	message's id or the request-id, and for a removed contact row its source""")
public class TechnicalLogEntry {

	@Schema(description = "What happened to the customer", examples = "ENGAGEMENT_CREATED")
	private String outcome;

	@Schema(description = "How the change came in", examples = "MESSAGE", allowableValues = {
		"MESSAGE", "REST", "SCHEDULER"
	})
	private String channel;

	@Schema(description = "The source of the message, or of the removed contact rows", examples = "SUPPORT_MANAGEMENT")
	private String source;

	@Schema(description = "The type of the message's object", examples = "ERRAND")
	private String objectType;

	@Schema(description = "The id of the message's object in the source, or of what a call changed, such as a note", examples = "f0882f1d-06bc-47fd-b017-1d8307f5ce95")
	private String objectId;

	@Schema(description = "The message's operation", examples = "UPDATE", allowableValues = {
		"UPDATE", "DELETE"
	})
	private String operation;

	@Schema(description = "The object's version in the source, from the message", examples = "3")
	private Long sourceVersion;

	@Schema(description = "The message's id", examples = "6f1d2c3b-4a5e-4f60-8b7a-9c0d1e2f3a4b")
	private String messageId;

	@Schema(description = "The request-id of the message or the call", examples = "c4f1a2b3-d5e6-4f70-8a9b-0c1d2e3f4a5b")
	private String requestId;

	@Schema(description = "The caller of a change over REST, from X-Sent-By", examples = "joe01doe")
	private String performedBy;

	@Schema(description = "The customer's new protection level, for PROTECTION_CHANGED", examples = "SECRECY_MARKING")
	private String protectionLevel;

	@Schema(description = "When the row was written", examples = "2026-11-03T08:00:00.123+01:00")
	private OffsetDateTime created;

	public static TechnicalLogEntry create() {
		return new TechnicalLogEntry();
	}

	public String getOutcome() {
		return outcome;
	}

	public void setOutcome(final String outcome) {
		this.outcome = outcome;
	}

	public TechnicalLogEntry withOutcome(final String outcome) {
		this.outcome = outcome;
		return this;
	}

	public String getChannel() {
		return channel;
	}

	public void setChannel(final String channel) {
		this.channel = channel;
	}

	public TechnicalLogEntry withChannel(final String channel) {
		this.channel = channel;
		return this;
	}

	public String getSource() {
		return source;
	}

	public void setSource(final String source) {
		this.source = source;
	}

	public TechnicalLogEntry withSource(final String source) {
		this.source = source;
		return this;
	}

	public String getObjectType() {
		return objectType;
	}

	public void setObjectType(final String objectType) {
		this.objectType = objectType;
	}

	public TechnicalLogEntry withObjectType(final String objectType) {
		this.objectType = objectType;
		return this;
	}

	public String getObjectId() {
		return objectId;
	}

	public void setObjectId(final String objectId) {
		this.objectId = objectId;
	}

	public TechnicalLogEntry withObjectId(final String objectId) {
		this.objectId = objectId;
		return this;
	}

	public String getOperation() {
		return operation;
	}

	public void setOperation(final String operation) {
		this.operation = operation;
	}

	public TechnicalLogEntry withOperation(final String operation) {
		this.operation = operation;
		return this;
	}

	public Long getSourceVersion() {
		return sourceVersion;
	}

	public void setSourceVersion(final Long sourceVersion) {
		this.sourceVersion = sourceVersion;
	}

	public TechnicalLogEntry withSourceVersion(final Long sourceVersion) {
		this.sourceVersion = sourceVersion;
		return this;
	}

	public String getMessageId() {
		return messageId;
	}

	public void setMessageId(final String messageId) {
		this.messageId = messageId;
	}

	public TechnicalLogEntry withMessageId(final String messageId) {
		this.messageId = messageId;
		return this;
	}

	public String getRequestId() {
		return requestId;
	}

	public void setRequestId(final String requestId) {
		this.requestId = requestId;
	}

	public TechnicalLogEntry withRequestId(final String requestId) {
		this.requestId = requestId;
		return this;
	}

	public String getPerformedBy() {
		return performedBy;
	}

	public void setPerformedBy(final String performedBy) {
		this.performedBy = performedBy;
	}

	public TechnicalLogEntry withPerformedBy(final String performedBy) {
		this.performedBy = performedBy;
		return this;
	}

	public String getProtectionLevel() {
		return protectionLevel;
	}

	public void setProtectionLevel(final String protectionLevel) {
		this.protectionLevel = protectionLevel;
	}

	public TechnicalLogEntry withProtectionLevel(final String protectionLevel) {
		this.protectionLevel = protectionLevel;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public TechnicalLogEntry withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (o == null || getClass() != o.getClass()) {
			return false;
		}
		final var that = (TechnicalLogEntry) o;
		return Objects.equals(outcome, that.outcome)
			&& Objects.equals(channel, that.channel)
			&& Objects.equals(source, that.source)
			&& Objects.equals(objectType, that.objectType)
			&& Objects.equals(objectId, that.objectId)
			&& Objects.equals(operation, that.operation)
			&& Objects.equals(sourceVersion, that.sourceVersion)
			&& Objects.equals(messageId, that.messageId)
			&& Objects.equals(requestId, that.requestId)
			&& Objects.equals(performedBy, that.performedBy)
			&& Objects.equals(protectionLevel, that.protectionLevel)
			&& Objects.equals(created, that.created);
	}

	@Override
	public int hashCode() {
		return Objects.hash(outcome, channel, source, objectType, objectId, operation, sourceVersion, messageId, requestId, performedBy, protectionLevel, created);
	}

	@Override
	public String toString() {
		return "TechnicalLogEntry{"
			+ "outcome='" + outcome + '\''
			+ ", channel='" + channel + '\''
			+ ", source='" + source + '\''
			+ ", objectType='" + objectType + '\''
			+ ", objectId='" + objectId + '\''
			+ ", operation='" + operation + '\''
			+ ", sourceVersion=" + sourceVersion
			+ ", messageId='" + messageId + '\''
			+ ", requestId='" + requestId + '\''
			+ ", performedBy='" + performedBy + '\''
			+ ", protectionLevel='" + protectionLevel + '\''
			+ ", created=" + created
			+ '}';
	}
}
