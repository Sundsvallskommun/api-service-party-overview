package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

/**
 * An entity whose id is set by the caller, which tells Spring Data whether to persist it or merge it. An entity that
 * has not been read from or written to the database is new, so saving it inserts it, and a row with the same id that
 * another transaction has created gives a duplicate key. Without this, Spring Data would merge any entity with an id,
 * and the merge would read the other transaction's row and try to overwrite it.
 *
 * @param <T> the type of the id
 */
@MappedSuperclass
public abstract class AbstractAssignedIdEntity<T> implements Persistable<T> {

	@Transient
	private boolean stored;

	@PostLoad
	@PostPersist
	void onStored() {
		stored = true;
	}

	/**
	 * @return true until the entity has been read from or written to the database
	 */
	@Override
	public boolean isNew() {
		return !stored;
	}
}
