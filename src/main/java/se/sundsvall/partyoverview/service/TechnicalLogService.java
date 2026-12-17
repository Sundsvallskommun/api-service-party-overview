package se.sundsvall.partyoverview.service;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.api.model.TechnicalLogEntry;
import se.sundsvall.partyoverview.integration.db.DeadlockRetry;
import se.sundsvall.partyoverview.integration.db.TechnicalLogRepository;
import se.sundsvall.partyoverview.integration.db.TechnicalLogRepository.TechnicalLogId;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.Outcome;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.integration.db.model.TechnicalLogEntity;
import se.sundsvall.partyoverview.service.mapper.TechnicalLogMapper;
import se.sundsvall.partyoverview.service.model.LogContext;
import se.sundsvall.partyoverview.service.search.SearchIndexMarker;

import static org.apache.commons.lang3.StringUtils.truncate;
import static org.springframework.transaction.annotation.Propagation.MANDATORY;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CONTACT_REMOVED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CUSTOMER_DELETED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.PROTECTION_CHANGED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.STALE_MESSAGE_IGNORED;

/**
 * Writes, reads and deletes the technical log (§8).
 * <p>
 * A row is written in the transaction of the change it records, one row per customer and outcome. Every customer that
 * gets a row, except for {@code STALE_MESSAGE_IGNORED}, is marked for indexing in the same transaction. The mark is
 * prioritized when the customer or one of its contact rows is deleted, so that the data of a deleted person leaves the
 * index first.
 * <p>
 * The log is deleted in batches of {@code technical-log.delete-batch-size} rows, each batch in a transaction of its
 * own, so that the locks are held for a short time (§8.2).
 */
@Service
public class TechnicalLogService {

	private static final Logger LOG = LoggerFactory.getLogger(TechnicalLogService.class);
	private static final int REQUEST_ID_MAX_LENGTH = 255;
	private static final Set<Outcome> PRIORITIZED = Set.of(CONTACT_REMOVED, CUSTOMER_DELETED);

	private final TechnicalLogRepository technicalLogRepository;
	private final SearchIndexMarker searchIndexMarker;
	private final DeadlockRetry deadlockRetry;
	private final TechnicalLogProperties properties;
	private final Clock clock;

	public TechnicalLogService(final TechnicalLogRepository technicalLogRepository, final SearchIndexMarker searchIndexMarker, final DeadlockRetry deadlockRetry,
		final TechnicalLogProperties properties, final Clock clock) {
		this.technicalLogRepository = technicalLogRepository;
		this.searchIndexMarker = searchIndexMarker;
		this.deadlockRetry = deadlockRetry;
		this.properties = properties;
		this.clock = clock;
	}

	/**
	 * Logs an outcome for a customer. A {@code PROTECTION_CHANGED} gets the customer's protection level. Must be called
	 * in the transaction of the change.
	 *
	 * @param context  what the row says about the change
	 * @param customer the customer
	 * @param outcome  the outcome
	 */
	@Transactional(propagation = MANDATORY)
	public void log(final LogContext context, final CustomerEntity customer, final Outcome outcome) {
		final var protectionLevel = outcome == PROTECTION_CHANGED ? customer.getProtectionLevel() : null;
		writeRow(context, customer.getId(), customer.getMunicipalityId(), customer.getPartyId(), outcome, protectionLevel);
	}

	/**
	 * Logs an outcome for a customer. Must be called in the transaction of the change.
	 *
	 * @param context         what the row says about the change
	 * @param customerId      the customer's id, which is marked for indexing. May be null only for
	 *                        {@code STALE_MESSAGE_IGNORED}, which marks nothing.
	 * @param municipalityId  the customer's municipality
	 * @param partyId         the customer's partyId
	 * @param outcome         the outcome
	 * @param protectionLevel the new protection level for {@code PROTECTION_CHANGED}, otherwise null
	 */
	@Transactional(propagation = MANDATORY)
	public void log(final LogContext context, final String customerId, final String municipalityId, final String partyId, final Outcome outcome,
		final ProtectionLevel protectionLevel) {
		writeRow(context, customerId, municipalityId, partyId, outcome, protectionLevel);
	}

	private void writeRow(final LogContext context, final String customerId, final String municipalityId, final String partyId, final Outcome outcome,
		final ProtectionLevel protectionLevel) {
		technicalLogRepository.save(TechnicalLogEntity.create()
			.withMunicipalityId(municipalityId)
			.withPartyId(partyId)
			.withChannel(context.channel())
			.withMessageId(context.messageId())
			.withRequestId(truncate(context.requestId(), REQUEST_ID_MAX_LENGTH))
			.withSource(context.source())
			.withObjectType(context.objectType())
			.withObjectId(context.objectId())
			.withOperation(context.operation())
			.withSourceVersion(context.sourceVersion())
			.withOutcome(outcome)
			.withPerformedBy(context.performedBy())
			.withProtectionLevel(protectionLevel));
		if (outcome != STALE_MESSAGE_IGNORED) {
			searchIndexMarker.mark(customerId, PRIORITIZED.contains(outcome));
		}
	}

	/**
	 * Reads a page of a party's technical log, also when the party is no customer, or no longer one.
	 *
	 * @param  municipalityId the municipality
	 * @param  partyId        the party's partyId, in any case
	 * @param  pageable       the page and its order
	 * @return                the page, empty when the party has no rows
	 */
	@Transactional(readOnly = true)
	public Page<TechnicalLogEntry> getPartyLog(final String municipalityId, final String partyId, final Pageable pageable) {
		return technicalLogRepository.findByMunicipalityIdAndPartyId(municipalityId, partyId.toLowerCase(Locale.ROOT), pageable)
			.map(TechnicalLogMapper::toTechnicalLogEntry);
	}

	/**
	 * Deletes a party's rows, also when the party is no customer, or no longer one, and logs the deletion without the
	 * partyId. Is not to be called in a transaction, since each batch runs in a transaction of its own. A batch that
	 * fails stops the deletion, and the batches before it stay deleted. The deletion is logged on INFO with the number
	 * of rows deleted, or on WARN with the number deleted before the failure.
	 *
	 * @param  municipalityId   the municipality
	 * @param  partyId          the party's partyId, in any case
	 * @param  createdBefore    only the rows created before it are deleted, or null for all of the party's rows
	 * @param  caller           the caller from {@code X-Sent-By}
	 * @throws ThrowableProblem 400 when {@code createdBefore} is in the future
	 */
	public void deletePartyLog(final String municipalityId, final String partyId, final OffsetDateTime createdBefore, final Identifier caller) {
		requireNotInFuture(createdBefore);
		final var lowerCasePartyId = partyId.toLowerCase(Locale.ROOT);
		deleteInBatches(limit -> createdBefore == null
			? technicalLogRepository.findIdsByMunicipalityIdAndPartyId(municipalityId, lowerCasePartyId, limit)
			: technicalLogRepository.findIdsByMunicipalityIdAndPartyIdAndCreatedBefore(municipalityId, lowerCasePartyId, createdBefore, limit),
			(completed, deleted) -> logDeletion(completed, caller, municipalityId, createdBefore, true, deleted));
	}

	/**
	 * Deletes a municipality's rows that were created before a point in time. Is not to be called in a transaction,
	 * since each batch runs in a transaction of its own. A batch that fails stops the deletion, and the batches before it
	 * stay deleted. The deletion is logged on INFO with the number of rows deleted, or on WARN with the number deleted
	 * before the failure.
	 *
	 * @param  municipalityId   the municipality
	 * @param  createdBefore    only the rows created before it are deleted, never null
	 * @param  caller           the caller from {@code X-Sent-By}
	 * @throws ThrowableProblem 400 when {@code createdBefore} is in the future
	 */
	public void deleteMunicipalityLog(final String municipalityId, final OffsetDateTime createdBefore, final Identifier caller) {
		requireNotInFuture(createdBefore);
		deleteInBatches(limit -> technicalLogRepository.findIdsByMunicipalityIdAndCreatedBefore(municipalityId, createdBefore, limit),
			(completed, deleted) -> logDeletion(completed, caller, municipalityId, createdBefore, false, deleted));
	}

	/**
	 * Deletes the rows in every municipality whose {@code created} is older than {@code technical-log.retention},
	 * counted back from the clock's current time in its zone, with the zone's offset on the day the count ends at. Is not
	 * to be called in a transaction, since each batch runs in a transaction of its own. The number of rows deleted is
	 * logged on INFO, or on WARN with the number deleted before a batch failed.
	 */
	public void purge() {
		final var cutoff = ZonedDateTime.now(clock).minus(properties.retention()).toOffsetDateTime();
		deleteInBatches(limit -> technicalLogRepository.findIdsByCreatedBefore(cutoff, limit), (completed, deleted) -> {
			if (completed) {
				LOG.info("The retention purge deleted {} rows created before {} from the technical log", deleted, cutoff);
			} else {
				LOG.warn("The retention purge failed after deleting {} rows created before {} from the technical log", deleted, cutoff);
			}
		});
	}

	/**
	 * Reads at most a batch of ids and deletes them, in a transaction per batch, until a batch has fewer ids than the
	 * batch size. The outcome is logged also when a batch fails, before the failure is thrown on.
	 *
	 * @param nextBatch   reads the ids of the next rows to delete, at most the limit
	 * @param deletionLog logs whether the deletion was completed, and the number of rows deleted
	 */
	private void deleteInBatches(final Function<Limit, List<TechnicalLogId>> nextBatch, final DeletionLog deletionLog) {
		final var limit = Limit.of(properties.deleteBatchSize());
		var deleted = 0L;
		var completed = false;
		try {
			Batch batch;
			do {
				batch = deadlockRetry.execute(() -> {
					final var ids = nextBatch.apply(limit).stream().map(TechnicalLogId::getId).toList();
					return new Batch(ids.size(), ids.isEmpty() ? 0 : technicalLogRepository.deleteAllByIdIn(ids));
				});
				deleted += batch.deleted();
			} while (batch.read() >= limit.max());
			completed = true;
		} finally {
			deletionLog.log(completed, deleted);
		}
	}

	private void requireNotInFuture(final OffsetDateTime createdBefore) {
		if (createdBefore != null && createdBefore.isAfter(OffsetDateTime.now(clock))) {
			throw Problem.badRequest("createdBefore must not be in the future");
		}
	}

	/**
	 * Logs who deleted rows over REST, and which, without the partyId, so that the deletion can be traced without
	 * pointing out the deleted person: on INFO when the deletion was completed, and on WARN when a batch failed. The
	 * caller and the municipality come from the request, and are logged with each line break as a space and without
	 * other characters outside printable ASCII.
	 */
	private static void logDeletion(final boolean completed, final Identifier caller, final String municipalityId, final OffsetDateTime createdBefore,
		final boolean forParty, final long deleted) {
		final var sanitizedCaller = sanitizeForLogging(caller.toHeaderValue());
		final var sanitizedMunicipalityId = sanitizeForLogging(municipalityId);
		if (completed) {
			LOG.info("The technical log was deleted over REST by {}: municipality {}, createdBefore {}, one party: {}, rows deleted: {}",
				sanitizedCaller, sanitizedMunicipalityId, createdBefore, forParty, deleted);
		} else {
			LOG.warn("A deletion of the technical log over REST by {} failed: municipality {}, createdBefore {}, one party: {}, rows deleted before the failure: {}",
				sanitizedCaller, sanitizedMunicipalityId, createdBefore, forParty, deleted);
		}
	}

	/**
	 * Logs the outcome of a deletion in batches.
	 */
	@FunctionalInterface
	private interface DeletionLog {

		/**
		 * @param completed true if every batch was deleted, false if a batch failed
		 * @param deleted   the number of rows deleted, before the failure when a batch failed
		 */
		void log(boolean completed, long deleted);
	}

	/**
	 * @param read    the number of ids read
	 * @param deleted the number of rows deleted
	 */
	private record Batch(int read, int deleted) {
	}
}
