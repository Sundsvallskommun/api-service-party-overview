package se.sundsvall.partyoverview.integration.db;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import se.sundsvall.partyoverview.integration.db.model.RegistryPersonEntity;
import se.sundsvall.partyoverview.integration.db.transaction.DeadlockRetry;

import static jakarta.persistence.LockModeType.PESSIMISTIC_WRITE;

public interface RegistryPersonRepository extends JpaRepository<RegistryPersonEntity, String> {

	/**
	 * @param  partyId the person's partyId
	 * @return         the person's row, or empty if there is none
	 */
	Optional<RegistryPersonEntity> findByPartyId(String partyId);

	/**
	 * Reads persons' rows without locking them.
	 *
	 * @param  partyIds the persons' partyIds
	 * @return          the rows that exist
	 */
	List<RegistryPersonEntity> findByPartyIdIn(Collection<String> partyIds);

	/**
	 * Reads the person's row and locks it until the transaction ends ({@code SELECT … FOR UPDATE}). The caller locks the
	 * customers that point at the person first. A row that is missing is created with {@code saveAndFlush}, and a row that
	 * another transaction creates at the same time gives a duplicate key, which {@link DeadlockRetry} runs again.
	 *
	 * @param  partyId the person's partyId
	 * @return         the locked row, or empty if there is none
	 */
	@Lock(PESSIMISTIC_WRITE)
	Optional<RegistryPersonEntity> findForUpdateByPartyId(String partyId);

	/**
	 * Reads, without locking them, the next rows in id order that the nightly check is to look up: those that have not
	 * been checked since the run started. A derived query has no parentheses, so the id is stated in both parts of the
	 * condition, which is {@code (id > afterId and checked is null) or (id > afterId and checked < started)}.
	 *
	 * @param  afterId     the id that the rows come after, or the empty string from the start
	 * @param  sameAfterId the same id again
	 * @param  started     when the run started
	 * @param  limit       the most rows to read
	 * @return             the rows
	 */
	List<PersonToCheck> findByIdGreaterThanAndCheckedIsNullOrIdGreaterThanAndCheckedLessThanOrderByIdAsc(String afterId, String sameAfterId,
		OffsetDateTime started, Limit limit);

	/**
	 * Reads, without locking them, the next rows in id order that neither a customer nor a contact row points at.
	 *
	 * @param  afterId the id that the rows come after, or the empty string from the start
	 * @param  limit   the most rows to read
	 * @return         the rows
	 */
	// Anti-joins, since MariaDB may run NOT EXISTS by reading each of the tables whole in every batch
	@Query("""
		select p.id as id, p.partyId as partyId from RegistryPersonEntity p
		left join CustomerEntity c on c.registryPartyId = p.partyId
		left join ContactEntity k on k.registryPartyId = p.partyId
		where p.id > :afterId and c.id is null and k.id is null
		order by p.id""")
	List<PersonKey> findUnreferencedAfter(String afterId, Limit limit);

	/**
	 * Deletes the rows among the ids that neither a customer nor a contact row points at when the statement runs, with
	 * one statement. Must be called in a transaction, which has locked the customers and the contact rows that point at
	 * the persons first, so that the statement does not wait for them while it holds the persons' rows.
	 *
	 * @param  ids the rows' ids
	 * @return     the number of rows deleted
	 */
	@Modifying
	@Query("""
		delete from RegistryPersonEntity p
		where p.id in :ids
		and not exists (select 1 from CustomerEntity c where c.registryPartyId = p.partyId)
		and not exists (select 1 from ContactEntity k where k.registryPartyId = p.partyId)""")
	int deleteUnreferencedByIdIn(Collection<String> ids);

	/**
	 * Counts the persons that have not been checked since a point in time: whose last check was before it, or that were
	 * never checked and whose row was created before it.
	 *
	 * @param  checkedBefore the point in time, for the rows that have been checked
	 * @param  createdBefore the same point in time, for the rows that have not
	 * @return               the number of persons
	 */
	long countByCheckedBeforeOrCheckedIsNullAndCreatedBefore(OffsetDateTime checkedBefore, OffsetDateTime createdBefore);

	/**
	 * A person's row, by its id and the person's partyId.
	 */
	interface PersonKey {

		String getId();

		String getPartyId();
	}

	/**
	 * A row that the nightly check is to look up.
	 */
	interface PersonToCheck extends PersonKey {

		String getMunicipalityId();
	}

	/**
	 * A customer or a contact row that points at a person in {@code registry_person}.
	 */
	interface PersonReference {

		String getRegistryPartyId();
	}

	/**
	 * A person that customers or contact rows point at but that has no row, with a municipality to create the row with.
	 */
	interface MissingPerson {

		String getPartyId();

		String getMunicipalityId();
	}
}
