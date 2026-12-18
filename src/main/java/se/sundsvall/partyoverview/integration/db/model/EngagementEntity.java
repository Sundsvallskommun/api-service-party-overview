package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.TimeZoneStorage;
import org.hibernate.annotations.UuidGenerator;

import static jakarta.persistence.EnumType.STRING;
import static jakarta.persistence.FetchType.LAZY;
import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.hibernate.annotations.OnDeleteAction.CASCADE;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/**
 * An object in a source seen from one customer: one row per source object and customer.
 */
@Entity
@Table(name = "engagement",
	uniqueConstraints = @UniqueConstraint(name = "uq_engagement_source_object_customer_id", columnNames = {
		"municipality_id", "object_type", "object_id", "source", "customer_id"
	}),
	indexes = {
		@Index(name = "idx_engagement_customer_id_source_modified", columnList = "customer_id, source_modified"),
		@Index(name = "idx_engagement_customer_id_source_created", columnList = "customer_id, source_created"),
		@Index(name = "idx_engagement_customer_id_object_type_source_modified", columnList = "customer_id, object_type, source_modified"),
		@Index(name = "idx_engagement_customer_id_object_type_source_created", columnList = "customer_id, object_type, source_created"),
		@Index(name = "idx_engagement_customer_id_party_protection", columnList = "customer_id, party_protection")
	})
public class EngagementEntity {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	private String id;

	@ManyToOne(fetch = LAZY, optional = false)
	@JoinColumn(name = "customer_id", nullable = false, foreignKey = @ForeignKey(name = "fk_engagement_customer_id"))
	@OnDelete(action = CASCADE)
	private CustomerEntity customer;

	@Column(name = "municipality_id", length = 8, nullable = false)
	private String municipalityId;

	@Column(name = "namespace", length = 32)
	private String namespace;

	@Enumerated(STRING)
	@Column(name = "object_type", columnDefinition = "varchar(32)", nullable = false)
	private ObjectType objectType;

	@Column(name = "source", length = 64, nullable = false)
	private String source;

	@Column(name = "object_id", length = 255, nullable = false)
	private String objectId;

	@Column(name = "reference", length = 255)
	private String reference;

	@Column(name = "category", length = 255)
	private String category;

	@Column(name = "title", length = 512)
	private String title;

	@Column(name = "status", length = 255)
	private String status;

	@Enumerated(STRING)
	@Column(name = "party_protection", columnDefinition = "varchar(32)")
	private ProtectionLevel partyProtection;

	@Column(name = "valid_from")
	private LocalDate validFrom;

	@Column(name = "valid_to")
	private LocalDate validTo;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "source_created")
	private OffsetDateTime sourceCreated;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "source_modified", nullable = false)
	private OffsetDateTime sourceModified;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "modified")
	private OffsetDateTime modified;

	public static EngagementEntity create() {
		return new EngagementEntity();
	}

	@PrePersist
	void onCreate() {
		created = now(systemDefault()).truncatedTo(MILLIS);
	}

	@PreUpdate
	void onUpdate() {
		modified = now(systemDefault()).truncatedTo(MILLIS);
	}

	public String getId() {
		return id;
	}

	public void setId(final String id) {
		this.id = id;
	}

	public EngagementEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public CustomerEntity getCustomer() {
		return customer;
	}

	public void setCustomer(final CustomerEntity customer) {
		this.customer = customer;
	}

	public EngagementEntity withCustomer(final CustomerEntity customer) {
		this.customer = customer;
		return this;
	}

	public String getMunicipalityId() {
		return municipalityId;
	}

	public void setMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
	}

	public EngagementEntity withMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
		return this;
	}

	public String getNamespace() {
		return namespace;
	}

	public void setNamespace(final String namespace) {
		this.namespace = namespace;
	}

	public EngagementEntity withNamespace(final String namespace) {
		this.namespace = namespace;
		return this;
	}

	public ObjectType getObjectType() {
		return objectType;
	}

	public void setObjectType(final ObjectType objectType) {
		this.objectType = objectType;
	}

	public EngagementEntity withObjectType(final ObjectType objectType) {
		this.objectType = objectType;
		return this;
	}

	public String getSource() {
		return source;
	}

	public void setSource(final String source) {
		this.source = source;
	}

	public EngagementEntity withSource(final String source) {
		this.source = source;
		return this;
	}

	public String getObjectId() {
		return objectId;
	}

	public void setObjectId(final String objectId) {
		this.objectId = objectId;
	}

	public EngagementEntity withObjectId(final String objectId) {
		this.objectId = objectId;
		return this;
	}

	public String getReference() {
		return reference;
	}

	public void setReference(final String reference) {
		this.reference = reference;
	}

	public EngagementEntity withReference(final String reference) {
		this.reference = reference;
		return this;
	}

	public String getCategory() {
		return category;
	}

	public void setCategory(final String category) {
		this.category = category;
	}

	public EngagementEntity withCategory(final String category) {
		this.category = category;
		return this;
	}

	public String getTitle() {
		return title;
	}

	public void setTitle(final String title) {
		this.title = title;
	}

	public EngagementEntity withTitle(final String title) {
		this.title = title;
		return this;
	}

	public String getStatus() {
		return status;
	}

	public void setStatus(final String status) {
		this.status = status;
	}

	public EngagementEntity withStatus(final String status) {
		this.status = status;
		return this;
	}

	public ProtectionLevel getPartyProtection() {
		return partyProtection;
	}

	public void setPartyProtection(final ProtectionLevel partyProtection) {
		this.partyProtection = partyProtection;
	}

	public EngagementEntity withPartyProtection(final ProtectionLevel partyProtection) {
		this.partyProtection = partyProtection;
		return this;
	}

	public LocalDate getValidFrom() {
		return validFrom;
	}

	public void setValidFrom(final LocalDate validFrom) {
		this.validFrom = validFrom;
	}

	public EngagementEntity withValidFrom(final LocalDate validFrom) {
		this.validFrom = validFrom;
		return this;
	}

	public LocalDate getValidTo() {
		return validTo;
	}

	public void setValidTo(final LocalDate validTo) {
		this.validTo = validTo;
	}

	public EngagementEntity withValidTo(final LocalDate validTo) {
		this.validTo = validTo;
		return this;
	}

	public OffsetDateTime getSourceCreated() {
		return sourceCreated;
	}

	public void setSourceCreated(final OffsetDateTime sourceCreated) {
		this.sourceCreated = sourceCreated;
	}

	public EngagementEntity withSourceCreated(final OffsetDateTime sourceCreated) {
		this.sourceCreated = sourceCreated;
		return this;
	}

	public OffsetDateTime getSourceModified() {
		return sourceModified;
	}

	public void setSourceModified(final OffsetDateTime sourceModified) {
		this.sourceModified = sourceModified;
	}

	public EngagementEntity withSourceModified(final OffsetDateTime sourceModified) {
		this.sourceModified = sourceModified;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public EngagementEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public OffsetDateTime getModified() {
		return modified;
	}

	public void setModified(final OffsetDateTime modified) {
		this.modified = modified;
	}

	public EngagementEntity withModified(final OffsetDateTime modified) {
		this.modified = modified;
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
		final var that = (EngagementEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(idOf(customer), idOf(that.customer))
			&& Objects.equals(municipalityId, that.municipalityId)
			&& Objects.equals(namespace, that.namespace)
			&& Objects.equals(objectType, that.objectType)
			&& Objects.equals(source, that.source)
			&& Objects.equals(objectId, that.objectId)
			&& Objects.equals(reference, that.reference)
			&& Objects.equals(category, that.category)
			&& Objects.equals(title, that.title)
			&& Objects.equals(status, that.status)
			&& Objects.equals(partyProtection, that.partyProtection)
			&& Objects.equals(validFrom, that.validFrom)
			&& Objects.equals(validTo, that.validTo)
			&& Objects.equals(sourceCreated, that.sourceCreated)
			&& Objects.equals(sourceModified, that.sourceModified)
			&& Objects.equals(created, that.created)
			&& Objects.equals(modified, that.modified);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, idOf(customer), municipalityId, namespace, objectType, source, objectId, reference, category, title, status, partyProtection, validFrom, validTo, sourceCreated, sourceModified, created, modified);
	}

	@Override
	public String toString() {
		return "EngagementEntity{"
			+ "id='" + id + '\''
			+ ", customer='" + idOf(customer) + '\''
			+ ", municipalityId='" + municipalityId + '\''
			+ ", namespace='" + namespace + '\''
			+ ", objectType=" + objectType
			+ ", source='" + source + '\''
			+ ", objectId='" + objectId + '\''
			+ ", reference='" + reference + '\''
			+ ", category='" + category + '\''
			+ ", title='" + title + '\''
			+ ", status='" + status + '\''
			+ ", partyProtection=" + partyProtection
			+ ", validFrom=" + validFrom
			+ ", validTo=" + validTo
			+ ", sourceCreated=" + sourceCreated
			+ ", sourceModified=" + sourceModified
			+ ", created=" + created
			+ ", modified=" + modified
			+ '}';
	}

	private static String idOf(final CustomerEntity entity) {
		return entity == null ? null : entity.getId();
	}
}
