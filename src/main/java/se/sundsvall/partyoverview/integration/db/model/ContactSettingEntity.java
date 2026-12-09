package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.TimeZoneStorage;
import org.hibernate.annotations.UuidGenerator;

import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.hibernate.annotations.OnDeleteAction.CASCADE;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/**
 * A contact setting from ContactSettings, one per municipality and partyId, also for parties that are
 * not customers.
 */
@Entity
@Table(name = "contact_setting",
	uniqueConstraints = {
		@UniqueConstraint(name = "uq_contact_setting_municipality_id_party_id", columnNames = {
			"municipality_id", "party_id"
		}),
		@UniqueConstraint(name = "uq_contact_setting_setting_id", columnNames = "setting_id")
	})
public class ContactSettingEntity {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	private String id;

	@Column(name = "municipality_id", length = 8, nullable = false)
	private String municipalityId;

	@Column(name = "party_id", length = 36, nullable = false)
	private String partyId;

	@Column(name = "setting_id", length = 255, nullable = false)
	private String settingId;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "source_modified", nullable = false)
	private OffsetDateTime sourceModified;

	@ElementCollection
	@CollectionTable(name = "contact_setting_channel", joinColumns = @JoinColumn(name = "contact_setting_id"), foreignKey = @ForeignKey(name = "fk_contact_setting_channel_contact_setting_id"))
	@OnDelete(action = CASCADE)
	private Set<ChannelEmbeddable> channels = new HashSet<>();

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "modified")
	private OffsetDateTime modified;

	public static ContactSettingEntity create() {
		return new ContactSettingEntity();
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

	public ContactSettingEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public String getMunicipalityId() {
		return municipalityId;
	}

	public void setMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
	}

	public ContactSettingEntity withMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
		return this;
	}

	public String getPartyId() {
		return partyId;
	}

	public void setPartyId(final String partyId) {
		this.partyId = partyId;
	}

	public ContactSettingEntity withPartyId(final String partyId) {
		this.partyId = partyId;
		return this;
	}

	public String getSettingId() {
		return settingId;
	}

	public void setSettingId(final String settingId) {
		this.settingId = settingId;
	}

	public ContactSettingEntity withSettingId(final String settingId) {
		this.settingId = settingId;
		return this;
	}

	public OffsetDateTime getSourceModified() {
		return sourceModified;
	}

	public void setSourceModified(final OffsetDateTime sourceModified) {
		this.sourceModified = sourceModified;
	}

	public ContactSettingEntity withSourceModified(final OffsetDateTime sourceModified) {
		this.sourceModified = sourceModified;
		return this;
	}

	public Set<ChannelEmbeddable> getChannels() {
		return channels;
	}

	public void setChannels(final Set<ChannelEmbeddable> channels) {
		this.channels = channels;
	}

	public ContactSettingEntity withChannels(final Set<ChannelEmbeddable> channels) {
		this.channels = channels;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public ContactSettingEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public OffsetDateTime getModified() {
		return modified;
	}

	public void setModified(final OffsetDateTime modified) {
		this.modified = modified;
	}

	public ContactSettingEntity withModified(final OffsetDateTime modified) {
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
		final var that = (ContactSettingEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(municipalityId, that.municipalityId)
			&& Objects.equals(partyId, that.partyId)
			&& Objects.equals(settingId, that.settingId)
			&& Objects.equals(sourceModified, that.sourceModified)
			&& Objects.equals(created, that.created)
			&& Objects.equals(modified, that.modified);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, municipalityId, partyId, settingId, sourceModified, created, modified);
	}

	@Override
	public String toString() {
		return "ContactSettingEntity{"
			+ "id='" + id + '\''
			+ ", municipalityId='" + municipalityId + '\''
			+ ", partyId='" + partyId + '\''
			+ ", settingId='" + settingId + '\''
			+ ", sourceModified=" + sourceModified
			+ ", created=" + created
			+ ", modified=" + modified
			+ '}';
	}
}
