package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.Objects;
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
 * An attachment on a note, without its content. A row is never changed.
 */
@Entity
@Table(name = "note_attachment",
	indexes = @Index(name = "idx_note_attachment_note_id_created", columnList = "note_id, created"))
public class NoteAttachmentEntity {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	private String id;

	@ManyToOne(fetch = LAZY, optional = false)
	@JoinColumn(name = "note_id", nullable = false, foreignKey = @ForeignKey(name = "fk_note_attachment_note_id"))
	@OnDelete(action = CASCADE)
	private NoteEntity note;

	@Column(name = "file_name", length = 255, nullable = false)
	private String fileName;

	@Column(name = "mime_type", length = 255, nullable = false)
	private String mimeType;

	@Column(name = "file_size", nullable = false)
	private long fileSize;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	@Column(name = "created_by", length = 255, nullable = false)
	private String createdBy;

	public static NoteAttachmentEntity create() {
		return new NoteAttachmentEntity();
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

	public NoteAttachmentEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public NoteEntity getNote() {
		return note;
	}

	public void setNote(final NoteEntity note) {
		this.note = note;
	}

	public NoteAttachmentEntity withNote(final NoteEntity note) {
		this.note = note;
		return this;
	}

	public String getFileName() {
		return fileName;
	}

	public void setFileName(final String fileName) {
		this.fileName = fileName;
	}

	public NoteAttachmentEntity withFileName(final String fileName) {
		this.fileName = fileName;
		return this;
	}

	public String getMimeType() {
		return mimeType;
	}

	public void setMimeType(final String mimeType) {
		this.mimeType = mimeType;
	}

	public NoteAttachmentEntity withMimeType(final String mimeType) {
		this.mimeType = mimeType;
		return this;
	}

	public long getFileSize() {
		return fileSize;
	}

	public void setFileSize(final long fileSize) {
		this.fileSize = fileSize;
	}

	public NoteAttachmentEntity withFileSize(final long fileSize) {
		this.fileSize = fileSize;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public NoteAttachmentEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public String getCreatedBy() {
		return createdBy;
	}

	public void setCreatedBy(final String createdBy) {
		this.createdBy = createdBy;
	}

	public NoteAttachmentEntity withCreatedBy(final String createdBy) {
		this.createdBy = createdBy;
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
		final var that = (NoteAttachmentEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(idOf(note), idOf(that.note))
			&& Objects.equals(fileName, that.fileName)
			&& Objects.equals(mimeType, that.mimeType)
			&& fileSize == that.fileSize
			&& Objects.equals(created, that.created)
			&& Objects.equals(createdBy, that.createdBy);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, idOf(note), fileName, mimeType, fileSize, created, createdBy);
	}

	@Override
	public String toString() {
		return "NoteAttachmentEntity{"
			+ "id='" + id + '\''
			+ ", note='" + idOf(note) + '\''
			+ ", fileName='" + fileName + '\''
			+ ", mimeType='" + mimeType + '\''
			+ ", fileSize=" + fileSize
			+ ", created=" + created
			+ ", createdBy='" + createdBy + '\''
			+ '}';
	}

	private static String idOf(final NoteEntity entity) {
		return entity == null ? null : entity.getId();
	}
}
