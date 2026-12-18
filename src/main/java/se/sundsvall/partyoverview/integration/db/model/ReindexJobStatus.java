package se.sundsvall.partyoverview.integration.db.model;

/**
 * The status of a reindexing job (§6.2).
 */
public enum ReindexJobStatus {

	/** MassIndexer is running, and the job writes its heartbeat regularly. */
	RUNNING,

	/** MassIndexer is done, also when some customers could not be indexed. */
	COMPLETED,

	/** An error stopped MassIndexer, or OpenSearch or the database could not be used. */
	FAILED,

	/** The job stopped writing its heartbeat, as when its pod died. */
	INTERRUPTED
}
