package se.sundsvall.partyoverview.integration.db;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import se.sundsvall.partyoverview.integration.db.model.NoteHistoryEntity;

public interface NoteHistoryRepository extends JpaRepository<NoteHistoryEntity, String> {

	/**
	 * Reads a page of the note's history through {@code idx_note_history_note_id_occurred}.
	 *
	 * @param  noteId   the note's id
	 * @param  pageable the page and its order
	 * @return          the page
	 */
	Page<NoteHistoryEntity> findByNoteId(String noteId, Pageable pageable);
}
