package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.Objects;
import org.hibernate.annotations.OnDelete;

import static jakarta.persistence.FetchType.LAZY;
import static org.hibernate.annotations.OnDeleteAction.CASCADE;

/**
 * A change of a note.
 */
@Entity
@Table(name = "note_history",
	indexes = @Index(name = "idx_note_history_note_id_occurred", columnList = "note_id, occurred"))
public class NoteHistoryEntity extends AbstractHistoryEntity<NoteHistoryEntity> {

	@ManyToOne(fetch = LAZY, optional = false)
	@JoinColumn(name = "note_id", nullable = false, foreignKey = @ForeignKey(name = "fk_note_history_note_id"))
	@OnDelete(action = CASCADE)
	private NoteEntity note;

	public static NoteHistoryEntity create() {
		return new NoteHistoryEntity();
	}

	@Override
	protected NoteHistoryEntity self() {
		return this;
	}

	public NoteEntity getNote() {
		return note;
	}

	public void setNote(final NoteEntity note) {
		this.note = note;
	}

	public NoteHistoryEntity withNote(final NoteEntity note) {
		this.note = note;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (!super.equals(o)) {
			return false;
		}
		final var that = (NoteHistoryEntity) o;
		return Objects.equals(idOf(note), idOf(that.note));
	}

	@Override
	public int hashCode() {
		return Objects.hash(super.hashCode(), idOf(note));
	}

	@Override
	public String toString() {
		return "NoteHistoryEntity{"
			+ "id='" + getId() + '\''
			+ ", type='" + getType() + '\''
			+ ", description='" + getDescription() + '\''
			+ ", performedByType='" + getPerformedByType() + '\''
			+ ", performedBy='" + getPerformedBy() + '\''
			+ ", occurred=" + getOccurred()
			+ ", created=" + getCreated()
			+ ", note='" + idOf(note) + '\''
			+ '}';
	}

	private static String idOf(final NoteEntity entity) {
		return entity == null ? null : entity.getId();
	}
}
