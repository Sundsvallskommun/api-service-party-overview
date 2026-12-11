package se.sundsvall.partyoverview.integration.db;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import se.sundsvall.partyoverview.integration.db.model.RegistryPersonEntity;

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
}
