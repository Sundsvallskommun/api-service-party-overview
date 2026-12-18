package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.TimeZoneStorage;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.search.engine.backend.types.Projectable;
import org.hibernate.search.engine.backend.types.Sortable;
import org.hibernate.search.mapper.pojo.bridge.mapping.annotation.TypeBinderRef;
import org.hibernate.search.mapper.pojo.mapping.definition.annotation.FullTextField;
import org.hibernate.search.mapper.pojo.mapping.definition.annotation.Indexed;
import org.hibernate.search.mapper.pojo.mapping.definition.annotation.KeywordField;
import org.hibernate.search.mapper.pojo.mapping.definition.annotation.TypeBinding;
import se.sundsvall.partyoverview.integration.db.search.CustomerDocumentBinder;

import static jakarta.persistence.EnumType.STRING;
import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;
import static se.sundsvall.partyoverview.integration.db.search.SearchAnalysisConfigurer.NAME_SORT;
import static se.sundsvall.partyoverview.integration.db.search.SearchAnalysisConfigurer.TEXT;

/**
 * A customer: one per municipality and partyId. Indexed in the search index {@code customer} by the relay and the
 * reindexing, never when the entity changes (§6.2).
 */
@Indexed(index = "customer")
@TypeBinding(binder = @TypeBinderRef(type = CustomerDocumentBinder.class))
@Entity
@Table(name = "customer",
	uniqueConstraints = @UniqueConstraint(name = "uq_customer_municipality_id_party_id", columnNames = {
		"municipality_id", "party_id"
	}),
	indexes = {
		@Index(name = "idx_customer_party_id", columnList = "party_id"),
		@Index(name = "idx_customer_registry_party_id", columnList = "registry_party_id")
	})
public class CustomerEntity {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	@KeywordField(name = "id", sortable = Sortable.YES)
	private String id;

	@Column(name = "municipality_id", length = 8, nullable = false)
	@KeywordField
	private String municipalityId;

	@Column(name = "party_id", length = 36, nullable = false)
	private String partyId;

	@Enumerated(STRING)
	@Column(name = "party_type", columnDefinition = "varchar(16)", nullable = false)
	@KeywordField
	private PartyType partyType;

	@Column(name = "name", length = 255)
	@FullTextField(analyzer = TEXT)
	@KeywordField(name = "name_sort", normalizer = NAME_SORT, sortable = Sortable.YES)
	private String name;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "name_address_source_modified")
	private OffsetDateTime nameAddressSourceModified;

	@Enumerated(STRING)
	@Column(name = "protection_level", columnDefinition = "varchar(32)", nullable = false)
	@KeywordField(projectable = Projectable.YES)
	private ProtectionLevel protectionLevel;

	@Column(name = "registry_party_id", length = 36)
	private String registryPartyId;

	@Column(name = "registry_party_unknown", nullable = false)
	private boolean registryPartyUnknown;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "legal_entity_not_found_checked")
	private OffsetDateTime legalEntityNotFoundChecked;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "modified")
	private OffsetDateTime modified;

	public static CustomerEntity create() {
		return new CustomerEntity();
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

	public CustomerEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public String getMunicipalityId() {
		return municipalityId;
	}

	public void setMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
	}

	public CustomerEntity withMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
		return this;
	}

	public String getPartyId() {
		return partyId;
	}

	public void setPartyId(final String partyId) {
		this.partyId = partyId;
	}

	public CustomerEntity withPartyId(final String partyId) {
		this.partyId = partyId;
		return this;
	}

	public PartyType getPartyType() {
		return partyType;
	}

	public void setPartyType(final PartyType partyType) {
		this.partyType = partyType;
	}

	public CustomerEntity withPartyType(final PartyType partyType) {
		this.partyType = partyType;
		return this;
	}

	public String getName() {
		return name;
	}

	public void setName(final String name) {
		this.name = name;
	}

	public CustomerEntity withName(final String name) {
		this.name = name;
		return this;
	}

	public OffsetDateTime getNameAddressSourceModified() {
		return nameAddressSourceModified;
	}

	public void setNameAddressSourceModified(final OffsetDateTime nameAddressSourceModified) {
		this.nameAddressSourceModified = nameAddressSourceModified;
	}

	public CustomerEntity withNameAddressSourceModified(final OffsetDateTime nameAddressSourceModified) {
		this.nameAddressSourceModified = nameAddressSourceModified;
		return this;
	}

	public ProtectionLevel getProtectionLevel() {
		return protectionLevel;
	}

	public void setProtectionLevel(final ProtectionLevel protectionLevel) {
		this.protectionLevel = protectionLevel;
	}

	public CustomerEntity withProtectionLevel(final ProtectionLevel protectionLevel) {
		this.protectionLevel = protectionLevel;
		return this;
	}

	public String getRegistryPartyId() {
		return registryPartyId;
	}

	public void setRegistryPartyId(final String registryPartyId) {
		this.registryPartyId = registryPartyId;
	}

	public CustomerEntity withRegistryPartyId(final String registryPartyId) {
		this.registryPartyId = registryPartyId;
		return this;
	}

	public boolean isRegistryPartyUnknown() {
		return registryPartyUnknown;
	}

	public void setRegistryPartyUnknown(final boolean registryPartyUnknown) {
		this.registryPartyUnknown = registryPartyUnknown;
	}

	public CustomerEntity withRegistryPartyUnknown(final boolean registryPartyUnknown) {
		this.registryPartyUnknown = registryPartyUnknown;
		return this;
	}

	public OffsetDateTime getLegalEntityNotFoundChecked() {
		return legalEntityNotFoundChecked;
	}

	public void setLegalEntityNotFoundChecked(final OffsetDateTime legalEntityNotFoundChecked) {
		this.legalEntityNotFoundChecked = legalEntityNotFoundChecked;
	}

	public CustomerEntity withLegalEntityNotFoundChecked(final OffsetDateTime legalEntityNotFoundChecked) {
		this.legalEntityNotFoundChecked = legalEntityNotFoundChecked;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public CustomerEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public OffsetDateTime getModified() {
		return modified;
	}

	public void setModified(final OffsetDateTime modified) {
		this.modified = modified;
	}

	public CustomerEntity withModified(final OffsetDateTime modified) {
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
		final var that = (CustomerEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(municipalityId, that.municipalityId)
			&& Objects.equals(partyId, that.partyId)
			&& Objects.equals(partyType, that.partyType)
			&& Objects.equals(name, that.name)
			&& Objects.equals(nameAddressSourceModified, that.nameAddressSourceModified)
			&& Objects.equals(protectionLevel, that.protectionLevel)
			&& Objects.equals(registryPartyId, that.registryPartyId)
			&& registryPartyUnknown == that.registryPartyUnknown
			&& Objects.equals(legalEntityNotFoundChecked, that.legalEntityNotFoundChecked)
			&& Objects.equals(created, that.created)
			&& Objects.equals(modified, that.modified);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, municipalityId, partyId, partyType, name, nameAddressSourceModified, protectionLevel, registryPartyId, registryPartyUnknown, legalEntityNotFoundChecked, created, modified);
	}

	@Override
	public String toString() {
		return "CustomerEntity{"
			+ "id='" + id + '\''
			+ ", municipalityId='" + municipalityId + '\''
			+ ", partyId='" + partyId + '\''
			+ ", partyType=" + partyType
			+ ", name='" + name + '\''
			+ ", nameAddressSourceModified=" + nameAddressSourceModified
			+ ", protectionLevel=" + protectionLevel
			+ ", registryPartyId='" + registryPartyId + '\''
			+ ", registryPartyUnknown=" + registryPartyUnknown
			+ ", legalEntityNotFoundChecked=" + legalEntityNotFoundChecked
			+ ", created=" + created
			+ ", modified=" + modified
			+ '}';
	}
}
