package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.TimeZoneStorage;
import org.hibernate.annotations.UuidGenerator;

import static jakarta.persistence.EnumType.STRING;
import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/**
 * A row in the technical log: an outcome for a customer, with the message or call behind it. The log
 * has no foreign key to the customer and is not deleted with it.
 */
@Entity
@Table(name = "technical_log",
	indexes = {
		@Index(name = "idx_technical_log_municipality_id_party_id_created", columnList = "municipality_id, party_id, created"),
		@Index(name = "idx_technical_log_municipality_id_created", columnList = "municipality_id, created"),
		@Index(name = "idx_technical_log_created", columnList = "created")
	})
public class TechnicalLogEntity {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	private String id;

	@Column(name = "municipality_id", length = 8, nullable = false)
	private String municipalityId;

	@Column(name = "party_id", length = 36, nullable = false)
	private String partyId;

	@Enumerated(STRING)
	@Column(name = "channel", columnDefinition = "varchar(16)", nullable = false)
	private LogChannel channel;

	@Column(name = "message_id", length = 36)
	private String messageId;

	@Column(name = "request_id", length = 255)
	private String requestId;

	@Column(name = "source", length = 64)
	private String source;

	@Enumerated(STRING)
	@Column(name = "object_type", columnDefinition = "varchar(32)")
	private ObjectType objectType;

	@Column(name = "object_id", length = 255)
	private String objectId;

	@Enumerated(STRING)
	@Column(name = "operation", columnDefinition = "varchar(16)")
	private Operation operation;

	@Column(name = "source_version")
	private Long sourceVersion;

	@Enumerated(STRING)
	@Column(name = "outcome", columnDefinition = "varchar(32)", nullable = false)
	private Outcome outcome;

	@Column(name = "performed_by", length = 255)
	private String performedBy;

	@Enumerated(STRING)
	@Column(name = "protection_level", columnDefinition = "varchar(32)")
	private ProtectionLevel protectionLevel;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	public static TechnicalLogEntity create() {
		return new TechnicalLogEntity();
	}

	@PrePersist
	void onCreate() {
		created = now(systemDefault()).truncatedTo(MILLIS);
	}

	public String getId() {
		return id;
	}

	public void setId(final String id) {
		this.id = id;
	}

	public TechnicalLogEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public String getMunicipalityId() {
		return municipalityId;
	}

	public void setMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
	}

	public TechnicalLogEntity withMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
		return this;
	}

	public String getPartyId() {
		return partyId;
	}

	public void setPartyId(final String partyId) {
		this.partyId = partyId;
	}

	public TechnicalLogEntity withPartyId(final String partyId) {
		this.partyId = partyId;
		return this;
	}

	public LogChannel getChannel() {
		return channel;
	}

	public void setChannel(final LogChannel channel) {
		this.channel = channel;
	}

	public TechnicalLogEntity withChannel(final LogChannel channel) {
		this.channel = channel;
		return this;
	}

	public String getMessageId() {
		return messageId;
	}

	public void setMessageId(final String messageId) {
		this.messageId = messageId;
	}

	public TechnicalLogEntity withMessageId(final String messageId) {
		this.messageId = messageId;
		return this;
	}

	public String getRequestId() {
		return requestId;
	}

	public void setRequestId(final String requestId) {
		this.requestId = requestId;
	}

	public TechnicalLogEntity withRequestId(final String requestId) {
		this.requestId = requestId;
		return this;
	}

	public String getSource() {
		return source;
	}

	public void setSource(final String source) {
		this.source = source;
	}

	public TechnicalLogEntity withSource(final String source) {
		this.source = source;
		return this;
	}

	public ObjectType getObjectType() {
		return objectType;
	}

	public void setObjectType(final ObjectType objectType) {
		this.objectType = objectType;
	}

	public TechnicalLogEntity withObjectType(final ObjectType objectType) {
		this.objectType = objectType;
		return this;
	}

	public String getObjectId() {
		return objectId;
	}

	public void setObjectId(final String objectId) {
		this.objectId = objectId;
	}

	public TechnicalLogEntity withObjectId(final String objectId) {
		this.objectId = objectId;
		return this;
	}

	public Operation getOperation() {
		return operation;
	}

	public void setOperation(final Operation operation) {
		this.operation = operation;
	}

	public TechnicalLogEntity withOperation(final Operation operation) {
		this.operation = operation;
		return this;
	}

	public Long getSourceVersion() {
		return sourceVersion;
	}

	public void setSourceVersion(final Long sourceVersion) {
		this.sourceVersion = sourceVersion;
	}

	public TechnicalLogEntity withSourceVersion(final Long sourceVersion) {
		this.sourceVersion = sourceVersion;
		return this;
	}

	public Outcome getOutcome() {
		return outcome;
	}

	public void setOutcome(final Outcome outcome) {
		this.outcome = outcome;
	}

	public TechnicalLogEntity withOutcome(final Outcome outcome) {
		this.outcome = outcome;
		return this;
	}

	public String getPerformedBy() {
		return performedBy;
	}

	public void setPerformedBy(final String performedBy) {
		this.performedBy = performedBy;
	}

	public TechnicalLogEntity withPerformedBy(final String performedBy) {
		this.performedBy = performedBy;
		return this;
	}

	public ProtectionLevel getProtectionLevel() {
		return protectionLevel;
	}

	public void setProtectionLevel(final ProtectionLevel protectionLevel) {
		this.protectionLevel = protectionLevel;
	}

	public TechnicalLogEntity withProtectionLevel(final ProtectionLevel protectionLevel) {
		this.protectionLevel = protectionLevel;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public TechnicalLogEntity withCreated(final OffsetDateTime created) {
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
		final var that = (TechnicalLogEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(municipalityId, that.municipalityId)
			&& Objects.equals(partyId, that.partyId)
			&& Objects.equals(channel, that.channel)
			&& Objects.equals(messageId, that.messageId)
			&& Objects.equals(requestId, that.requestId)
			&& Objects.equals(source, that.source)
			&& Objects.equals(objectType, that.objectType)
			&& Objects.equals(objectId, that.objectId)
			&& Objects.equals(operation, that.operation)
			&& Objects.equals(sourceVersion, that.sourceVersion)
			&& Objects.equals(outcome, that.outcome)
			&& Objects.equals(performedBy, that.performedBy)
			&& Objects.equals(protectionLevel, that.protectionLevel)
			&& Objects.equals(created, that.created);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, municipalityId, partyId, channel, messageId, requestId, source, objectType, objectId, operation, sourceVersion, outcome, performedBy, protectionLevel, created);
	}

	@Override
	public String toString() {
		return "TechnicalLogEntity{"
			+ "id='" + id + '\''
			+ ", municipalityId='" + municipalityId + '\''
			+ ", partyId='" + partyId + '\''
			+ ", channel=" + channel
			+ ", messageId='" + messageId + '\''
			+ ", requestId='" + requestId + '\''
			+ ", source='" + source + '\''
			+ ", objectType=" + objectType
			+ ", objectId='" + objectId + '\''
			+ ", operation=" + operation
			+ ", sourceVersion=" + sourceVersion
			+ ", outcome=" + outcome
			+ ", performedBy='" + performedBy + '\''
			+ ", protectionLevel=" + protectionLevel
			+ ", created=" + created
			+ '}';
	}
}
