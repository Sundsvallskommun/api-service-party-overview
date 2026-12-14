package se.sundsvall.partyoverview.integration.db;

import org.springframework.data.jpa.repository.JpaRepository;
import se.sundsvall.partyoverview.integration.db.model.NoteEntity;

public interface NoteRepository extends JpaRepository<NoteEntity, String> {

	/**
	 * @param  customerId the customer's id
	 * @return            true if the customer has a note
	 */
	boolean existsByCustomerId(String customerId);
}
