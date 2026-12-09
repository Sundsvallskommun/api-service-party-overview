package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.sql.Blob;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.TimeZoneStorage;

import static jakarta.persistence.FetchType.LAZY;
import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.hibernate.annotations.OnDeleteAction.CASCADE;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/**
 * The content of an attachment, in a table of its own so that it is read only when the file is
 * fetched. The attachment's id is also the content's id.
 */
@Entity
@Table(name = "note_attachment_data")
public class NoteAttachmentDataEntity {

	@Id
	@Column(name = "note_attachment_id", length = 36)
	private String noteAttachmentId;

	@MapsId
	@OneToOne(fetch = LAZY, optional = false)
	@JoinColumn(name = "note_attachment_id", foreignKey = @ForeignKey(name = "fk_note_attachment_data_note_attachment_id"))
	@OnDelete(action = CASCADE)
	private NoteAttachmentEntity noteAttachment;

	@Lob
	@Column(name = "data", columnDefinition = "longblob", nullable = false)
	private Blob data;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	public static NoteAttachmentDataEntity create() {
		return new NoteAttachmentDataEntity();
	}

	@PrePersist
	void onCreate() {
		created = now(systemDefault()).truncatedTo(MILLIS);
	}

	public String getNoteAttachmentId() {
		return noteAttachmentId;
	}

	public void setNoteAttachmentId(final String noteAttachmentId) {
		this.noteAttachmentId = noteAttachmentId;
	}

	public NoteAttachmentDataEntity withNoteAttachmentId(final String noteAttachmentId) {
		this.noteAttachmentId = noteAttachmentId;
		return this;
	}

	public NoteAttachmentEntity getNoteAttachment() {
		return noteAttachment;
	}

	public void setNoteAttachment(final NoteAttachmentEntity noteAttachment) {
		this.noteAttachment = noteAttachment;
	}

	public NoteAttachmentDataEntity withNoteAttachment(final NoteAttachmentEntity noteAttachment) {
		this.noteAttachment = noteAttachment;
		return this;
	}

	public Blob getData() {
		return data;
	}

	public void setData(final Blob data) {
		this.data = data;
	}

	public NoteAttachmentDataEntity withData(final Blob data) {
		this.data = data;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public NoteAttachmentDataEntity withCreated(final OffsetDateTime created) {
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
		final var that = (NoteAttachmentDataEntity) o;
		return Objects.equals(noteAttachmentId, that.noteAttachmentId)
			&& Objects.equals(idOf(noteAttachment), idOf(that.noteAttachment))
			&& Objects.equals(data, that.data)
			&& Objects.equals(created, that.created);
	}

	@Override
	public int hashCode() {
		return Objects.hash(noteAttachmentId, idOf(noteAttachment), data, created);
	}

	@Override
	public String toString() {
		return "NoteAttachmentDataEntity{"
			+ "noteAttachmentId='" + noteAttachmentId + '\''
			+ ", noteAttachment='" + idOf(noteAttachment) + '\''
			+ ", data=" + data
			+ ", created=" + created
			+ '}';
	}

	private static String idOf(final NoteAttachmentEntity entity) {
		return entity == null ? null : entity.getId();
	}
}
