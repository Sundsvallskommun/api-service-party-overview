package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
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
import jakarta.persistence.Version;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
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
 * Contact details and contact persons: from the sources, from LegalEntity and from REST.
 */
@Entity
@Table(name = "contact",
	indexes = {
		@Index(name = "idx_contact_customer_id_engagement_id_namespace", columnList = "customer_id, engagement_id, namespace"),
		@Index(name = "idx_contact_engagement_id", columnList = "engagement_id"),
		@Index(name = "idx_contact_party_id", columnList = "party_id"),
		@Index(name = "idx_contact_registry_party_id", columnList = "registry_party_id")
	})
public class ContactEntity {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	private String id;

	@ManyToOne(fetch = LAZY, optional = false)
	@JoinColumn(name = "customer_id", nullable = false, foreignKey = @ForeignKey(name = "fk_contact_customer_id"))
	@OnDelete(action = CASCADE)
	private CustomerEntity customer;

	@ManyToOne(fetch = LAZY)
	@JoinColumn(name = "engagement_id", foreignKey = @ForeignKey(name = "fk_contact_engagement_id"))
	@OnDelete(action = CASCADE)
	private EngagementEntity engagement;

	@Column(name = "namespace", length = 32)
	private String namespace;

	@Column(name = "source", length = 64, nullable = false)
	private String source;

	@Enumerated(STRING)
	@Column(name = "contact_type", columnDefinition = "varchar(32)", nullable = false)
	private ContactType contactType;

	@Column(name = "party_id", length = 36)
	private String partyId;

	@Column(name = "registry_party_id", length = 36)
	private String registryPartyId;

	@Enumerated(STRING)
	@Column(name = "party_protection", columnDefinition = "varchar(32)")
	private ProtectionLevel partyProtection;

	@Enumerated(STRING)
	@Column(name = "fallback_protection", columnDefinition = "varchar(32)")
	private ProtectionLevel fallbackProtection;

	@Column(name = "name", length = 255)
	private String name;

	@Column(name = "role", length = 64)
	private String role;

	@Embedded
	private AddressEmbeddable address;

	@ElementCollection
	@CollectionTable(name = "contact_channel", joinColumns = @JoinColumn(name = "contact_id"), foreignKey = @ForeignKey(name = "fk_contact_channel_contact_id"))
	@OnDelete(action = CASCADE)
	private Set<ChannelEmbeddable> channels = new HashSet<>();

	@Version
	@Column(name = "version", nullable = false)
	private long version;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "modified")
	private OffsetDateTime modified;

	@Column(name = "created_by", length = 255)
	private String createdBy;

	@Column(name = "modified_by", length = 255)
	private String modifiedBy;

	public static ContactEntity create() {
		return new ContactEntity();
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

	public ContactEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public CustomerEntity getCustomer() {
		return customer;
	}

	public void setCustomer(final CustomerEntity customer) {
		this.customer = customer;
	}

	public ContactEntity withCustomer(final CustomerEntity customer) {
		this.customer = customer;
		return this;
	}

	public EngagementEntity getEngagement() {
		return engagement;
	}

	public void setEngagement(final EngagementEntity engagement) {
		this.engagement = engagement;
	}

	public ContactEntity withEngagement(final EngagementEntity engagement) {
		this.engagement = engagement;
		return this;
	}

	public String getNamespace() {
		return namespace;
	}

	public void setNamespace(final String namespace) {
		this.namespace = namespace;
	}

	public ContactEntity withNamespace(final String namespace) {
		this.namespace = namespace;
		return this;
	}

	public String getSource() {
		return source;
	}

	public void setSource(final String source) {
		this.source = source;
	}

	public ContactEntity withSource(final String source) {
		this.source = source;
		return this;
	}

	public ContactType getContactType() {
		return contactType;
	}

	public void setContactType(final ContactType contactType) {
		this.contactType = contactType;
	}

	public ContactEntity withContactType(final ContactType contactType) {
		this.contactType = contactType;
		return this;
	}

	public String getPartyId() {
		return partyId;
	}

	public void setPartyId(final String partyId) {
		this.partyId = partyId;
	}

	public ContactEntity withPartyId(final String partyId) {
		this.partyId = partyId;
		return this;
	}

	public String getRegistryPartyId() {
		return registryPartyId;
	}

	public void setRegistryPartyId(final String registryPartyId) {
		this.registryPartyId = registryPartyId;
	}

	public ContactEntity withRegistryPartyId(final String registryPartyId) {
		this.registryPartyId = registryPartyId;
		return this;
	}

	public ProtectionLevel getPartyProtection() {
		return partyProtection;
	}

	public void setPartyProtection(final ProtectionLevel partyProtection) {
		this.partyProtection = partyProtection;
	}

	public ContactEntity withPartyProtection(final ProtectionLevel partyProtection) {
		this.partyProtection = partyProtection;
		return this;
	}

	public ProtectionLevel getFallbackProtection() {
		return fallbackProtection;
	}

	public void setFallbackProtection(final ProtectionLevel fallbackProtection) {
		this.fallbackProtection = fallbackProtection;
	}

	public ContactEntity withFallbackProtection(final ProtectionLevel fallbackProtection) {
		this.fallbackProtection = fallbackProtection;
		return this;
	}

	public String getName() {
		return name;
	}

	public void setName(final String name) {
		this.name = name;
	}

	public ContactEntity withName(final String name) {
		this.name = name;
		return this;
	}

	public String getRole() {
		return role;
	}

	public void setRole(final String role) {
		this.role = role;
	}

	public ContactEntity withRole(final String role) {
		this.role = role;
		return this;
	}

	public AddressEmbeddable getAddress() {
		return address;
	}

	public void setAddress(final AddressEmbeddable address) {
		this.address = address;
	}

	public ContactEntity withAddress(final AddressEmbeddable address) {
		this.address = address;
		return this;
	}

	public Set<ChannelEmbeddable> getChannels() {
		return channels;
	}

	public void setChannels(final Set<ChannelEmbeddable> channels) {
		this.channels = channels;
	}

	public ContactEntity withChannels(final Set<ChannelEmbeddable> channels) {
		this.channels = channels;
		return this;
	}

	public long getVersion() {
		return version;
	}

	public void setVersion(final long version) {
		this.version = version;
	}

	public ContactEntity withVersion(final long version) {
		this.version = version;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public ContactEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public OffsetDateTime getModified() {
		return modified;
	}

	public void setModified(final OffsetDateTime modified) {
		this.modified = modified;
	}

	public ContactEntity withModified(final OffsetDateTime modified) {
		this.modified = modified;
		return this;
	}

	public String getCreatedBy() {
		return createdBy;
	}

	public void setCreatedBy(final String createdBy) {
		this.createdBy = createdBy;
	}

	public ContactEntity withCreatedBy(final String createdBy) {
		this.createdBy = createdBy;
		return this;
	}

	public String getModifiedBy() {
		return modifiedBy;
	}

	public void setModifiedBy(final String modifiedBy) {
		this.modifiedBy = modifiedBy;
	}

	public ContactEntity withModifiedBy(final String modifiedBy) {
		this.modifiedBy = modifiedBy;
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
		final var that = (ContactEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(idOf(customer), idOf(that.customer))
			&& Objects.equals(idOf(engagement), idOf(that.engagement))
			&& Objects.equals(namespace, that.namespace)
			&& Objects.equals(source, that.source)
			&& Objects.equals(contactType, that.contactType)
			&& Objects.equals(partyId, that.partyId)
			&& Objects.equals(registryPartyId, that.registryPartyId)
			&& Objects.equals(partyProtection, that.partyProtection)
			&& Objects.equals(fallbackProtection, that.fallbackProtection)
			&& Objects.equals(name, that.name)
			&& Objects.equals(role, that.role)
			&& Objects.equals(address, that.address)
			&& version == that.version
			&& Objects.equals(created, that.created)
			&& Objects.equals(modified, that.modified)
			&& Objects.equals(createdBy, that.createdBy)
			&& Objects.equals(modifiedBy, that.modifiedBy);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, idOf(customer), idOf(engagement), namespace, source, contactType, partyId, registryPartyId, partyProtection, fallbackProtection, name, role, address, version, created, modified, createdBy, modifiedBy);
	}

	@Override
	public String toString() {
		return "ContactEntity{"
			+ "id='" + id + '\''
			+ ", customer='" + idOf(customer) + '\''
			+ ", engagement='" + idOf(engagement) + '\''
			+ ", namespace='" + namespace + '\''
			+ ", source='" + source + '\''
			+ ", contactType=" + contactType
			+ ", partyId='" + partyId + '\''
			+ ", registryPartyId='" + registryPartyId + '\''
			+ ", partyProtection=" + partyProtection
			+ ", fallbackProtection=" + fallbackProtection
			+ ", name='" + name + '\''
			+ ", role='" + role + '\''
			+ ", address=" + address
			+ ", version=" + version
			+ ", created=" + created
			+ ", modified=" + modified
			+ ", createdBy='" + createdBy + '\''
			+ ", modifiedBy='" + modifiedBy + '\''
			+ '}';
	}

	private static String idOf(final CustomerEntity entity) {
		return entity == null ? null : entity.getId();
	}

	private static String idOf(final EngagementEntity entity) {
		return entity == null ? null : entity.getId();
	}
}
