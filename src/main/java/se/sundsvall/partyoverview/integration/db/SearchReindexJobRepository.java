package se.sundsvall.partyoverview.integration.db;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus;
import se.sundsvall.partyoverview.integration.db.model.SearchReindexJobEntity;

public interface SearchReindexJobRepository extends JpaRepository<SearchReindexJobEntity, String> {

	/**
	 * @return all jobs, the latest first
	 */
	List<SearchReindexJobEntity> findAllByOrderByCreatedDescIdDesc();

	/**
	 * @return the latest job, or empty if there is none
	 */
	Optional<SearchReindexJobEntity> findFirstByOrderByCreatedDescIdDesc();

	/**
	 * @param  status a status
	 * @return        the ids of the jobs that do not have the status, the latest first
	 */
	@Query("select j.id from SearchReindexJobEntity j where j.status <> :status order by j.created desc, j.id desc")
	List<String> findIdsByStatusNotOrderByCreatedDesc(ReindexJobStatus status);

	/**
	 * Sets {@code INTERRUPTED} on the running jobs, with the last heartbeat as {@code finished}. Called by a job that has
	 * taken the lock, which shows that no other job runs. Must be called in a transaction.
	 *
	 * @param  now the time the rows are changed, as {@code modified}
	 * @return     the number of jobs
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("""
		update SearchReindexJobEntity j
		   set j.status = se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.INTERRUPTED, j.finished = j.heartbeat, j.modified = :now
		 where j.status = se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.RUNNING""")
	int interruptRunning(OffsetDateTime now);

	/**
	 * @param  status         a status
	 * @param  heartbeatAfter the time that the heartbeat is to be later than
	 * @return                true if a job has the status and a later heartbeat
	 */
	boolean existsByStatusAndHeartbeatAfter(ReindexJobStatus status, OffsetDateTime heartbeatAfter);

	/**
	 * Writes the heartbeat of a running job. Must be called in a transaction.
	 *
	 * @param  id  the job's id
	 * @param  now the time, as {@code heartbeat} and {@code modified}
	 * @return     1 if the job is running, and 0 if it is not
	 */
	@Modifying
	@Query("""
		update SearchReindexJobEntity j set j.heartbeat = :now, j.modified = :now
		 where j.id = :id and j.status = se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.RUNNING""")
	int beat(String id, OffsetDateTime now);

	/**
	 * Ends a running job. Must be called in a transaction.
	 *
	 * @param  id     the job's id
	 * @param  status the job's new status
	 * @param  now    the time, as {@code finished} and {@code modified}
	 * @return        1 if the job was running, and 0 if it was not, as when another job has set {@code INTERRUPTED} on it
	 */
	@Modifying
	@Query("""
		update SearchReindexJobEntity j set j.status = :status, j.finished = :now, j.modified = :now
		 where j.id = :id and j.status = se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.RUNNING""")
	int finish(String id, ReindexJobStatus status, OffsetDateTime now);
}
