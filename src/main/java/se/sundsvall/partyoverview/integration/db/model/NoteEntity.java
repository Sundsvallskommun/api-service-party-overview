package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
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

import static jakarta.persistence.FetchType.LAZY;
import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.hibernate.annotations.OnDeleteAction.CASCADE;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/**
 * A note on a customer, written via REST.
 */
@Entity
@Table(name = "note",
	indexes = @Index(name = "idx_note_customer_id_namespace_created", columnList = "customer_id, namespace, created"))
public class NoteEntity {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	private String id;

	@ManyToOne(fetch = LAZY, optional = false)
	@JoinColumn(name = "customer_id", nullable = false, foreignKey = @ForeignKey(name = "fk_note_customer_id"))
	@OnDelete(action = CASCADE)
	private CustomerEntity customer;

	@Column(name = "namespace", length = 32)
	private String namespace;

	@Column(name = "subject", length = 255)
	private String subject;

	@Column(name = "body", columnDefinition = "text", nullable = false)
	private String body;

	@ElementCollection
	@CollectionTable(name = "note_participant", joinColumns = @JoinColumn(name = "note_id"), foreignKey = @ForeignKey(name = "fk_note_participant_note_id"))
	@OnDelete(action = CASCADE)
	private Set<ParticipantEmbeddable> participants = new HashSet<>();

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	@Column(name = "created_by", length = 255, nullable = false)
	private String createdBy;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "modified")
	private OffsetDateTime modified;

	@Column(name = "modified_by", length = 255)
	private String modifiedBy;

	@Version
	@Column(name = "version", nullable = false)
	private long version;

	public static NoteEntity create() {
		return new NoteEntity();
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

	public NoteEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public CustomerEntity getCustomer() {
		return customer;
	}

	public void setCustomer(final CustomerEntity customer) {
		this.customer = customer;
	}

	public NoteEntity withCustomer(final CustomerEntity customer) {
		this.customer = customer;
		return this;
	}

	public String getNamespace() {
		return namespace;
	}

	public void setNamespace(final String namespace) {
		this.namespace = namespace;
	}

	public NoteEntity withNamespace(final String namespace) {
		this.namespace = namespace;
		return this;
	}

	public String getSubject() {
		return subject;
	}

	public void setSubject(final String subject) {
		this.subject = subject;
	}

	public NoteEntity withSubject(final String subject) {
		this.subject = subject;
		return this;
	}

	public String getBody() {
		return body;
	}

	public void setBody(final String body) {
		this.body = body;
	}

	public NoteEntity withBody(final String body) {
		this.body = body;
		return this;
	}

	public Set<ParticipantEmbeddable> getParticipants() {
		return participants;
	}

	public void setParticipants(final Set<ParticipantEmbeddable> participants) {
		this.participants = participants;
	}

	public NoteEntity withParticipants(final Set<ParticipantEmbeddable> participants) {
		this.participants = participants;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public NoteEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public String getCreatedBy() {
		return createdBy;
	}

	public void setCreatedBy(final String createdBy) {
		this.createdBy = createdBy;
	}

	public NoteEntity withCreatedBy(final String createdBy) {
		this.createdBy = createdBy;
		return this;
	}

	public OffsetDateTime getModified() {
		return modified;
	}

	public void setModified(final OffsetDateTime modified) {
		this.modified = modified;
	}

	public NoteEntity withModified(final OffsetDateTime modified) {
		this.modified = modified;
		return this;
	}

	public String getModifiedBy() {
		return modifiedBy;
	}

	public void setModifiedBy(final String modifiedBy) {
		this.modifiedBy = modifiedBy;
	}

	public NoteEntity withModifiedBy(final String modifiedBy) {
		this.modifiedBy = modifiedBy;
		return this;
	}

	public long getVersion() {
		return version;
	}

	public void setVersion(final long version) {
		this.version = version;
	}

	public NoteEntity withVersion(final long version) {
		this.version = version;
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
		final var that = (NoteEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(idOf(customer), idOf(that.customer))
			&& Objects.equals(namespace, that.namespace)
			&& Objects.equals(subject, that.subject)
			&& Objects.equals(body, that.body)
			&& Objects.equals(created, that.created)
			&& Objects.equals(createdBy, that.createdBy)
			&& Objects.equals(modified, that.modified)
			&& Objects.equals(modifiedBy, that.modifiedBy)
			&& version == that.version;
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, idOf(customer), namespace, subject, body, created, createdBy, modified, modifiedBy, version);
	}

	@Override
	public String toString() {
		return "NoteEntity{"
			+ "id='" + id + '\''
			+ ", customer='" + idOf(customer) + '\''
			+ ", namespace='" + namespace + '\''
			+ ", subject='" + subject + '\''
			+ ", body='" + body + '\''
			+ ", created=" + created
			+ ", createdBy='" + createdBy + '\''
			+ ", modified=" + modified
			+ ", modifiedBy='" + modifiedBy + '\''
			+ ", version=" + version
			+ '}';
	}

	private static String idOf(final CustomerEntity entity) {
		return entity == null ? null : entity.getId();
	}
}
