package se.sundsvall.partyoverview.integration.db;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import se.sundsvall.partyoverview.integration.db.model.NoteEntity;

public interface NoteRepository extends JpaRepository<NoteEntity, String> {

	/**
	 * @param  customerId the customer's id
	 * @return            true if the customer has a note
	 */
	boolean existsByCustomerId(String customerId);

	/**
	 * @param  id         the note's id
	 * @param  customerId the customer's id
	 * @return            the note, or empty when the customer has no note with the id
	 */
	Optional<NoteEntity> findByIdAndCustomerId(String id, String customerId);

	/**
	 * Reads the ids of a page of the customer's notes.
	 *
	 * @param  customerId the customer's id
	 * @param  pageable   the page and its order
	 * @return            the page
	 */
	Page<NoteId> findIdsByCustomerId(String customerId, Pageable pageable);

	/**
	 * Reads the ids of a page of the customer's notes in some namespaces and without a namespace. A derived query has no
	 * parentheses, so the customer is stated in both parts of the condition, which is
	 * {@code (customer and namespace in …) or (customer and namespace is null)}.
	 *
	 * @param  customerId     the customer's id
	 * @param  namespaces     the namespaces, never empty
	 * @param  sameCustomerId the customer's id again
	 * @param  pageable       the page and its order
	 * @return                the page
	 */
	Page<NoteId> findIdsByCustomerIdAndNamespaceInOrCustomerIdAndNamespaceIsNull(String customerId, Collection<String> namespaces, String sameCustomerId,
		Pageable pageable);

	/**
	 * Reads notes with their participants in one query.
	 *
	 * @param  ids the notes' ids, never empty
	 * @return     the notes, with their participants, in no particular order
	 */
	@EntityGraph(attributePaths = "participants")
	List<NoteEntity> findWithParticipantsByIdIn(Collection<String> ids);

	/**
	 * A note's id.
	 */
	interface NoteId {

		String getId();
	}
}
