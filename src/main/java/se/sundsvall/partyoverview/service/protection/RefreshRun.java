package se.sundsvall.partyoverview.service.protection;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.partyoverview.integration.exception.AccessRefusedProblem;

import static java.util.stream.Collectors.joining;

/**
 * One run of the nightly check: goes through its passes in batches and counts what failed.
 * <p>
 * A 4xx from Citizen or LegalEntity is logged with its detail, which names only the integration and the status, and any
 * other failure only by its class, since its message can hold personal data. A customer or a person that failed on its
 * own is named by its partyId, so that the cause can be found.
 */
final class RefreshRun {

	private static final Logger LOG = LoggerFactory.getLogger(RefreshRun.class);

	private static final int MAXIMUM_SPLITS = 100;
	private static final int MAXIMUM_PARTY_IDS = 10;

	private final int batchSize;
	private final List<String> failedPartyIds = new ArrayList<>();
	private int failures;
	private int splits;

	/**
	 * @param batchSize the rows in a full batch
	 */
	RefreshRun(final int batchSize) {
		this.batchSize = batchSize;
	}

	/**
	 * Goes through a pass in batches, in the order of a unique key, and hands each batch that is not empty to the
	 * handler, until a batch is not full. Each batch is read after the last key of the batch before, so a batch whose
	 * handler fails is skipped and not read again. A batch that cannot be read ends the pass, since the key to go on from
	 * is unknown, and so does an {@link AccessRefusedProblem}, since every later call would be refused too.
	 *
	 * @param  pass    what the pass goes through, for the log
	 * @param  reader  reads the batch after a key
	 * @param  keyOf   the key of a row in a batch
	 * @param  handler handles a batch and counts what it did
	 * @return         the sum of what the handler counted for the batches that did not fail
	 */
	<T> int forEachBatch(final String pass, final BatchReader<T> reader, final Function<T, String> keyOf, final ToIntFunction<List<T>> handler) {
		final var limit = Limit.of(batchSize);
		var afterKey = "";
		var total = 0;
		List<T> batch;
		do {
			try {
				batch = reader.read(afterKey, limit);
			} catch (final RuntimeException e) {
				failures++;
				LOG.warn("A batch in the nightly check's pass over {} could not be read ({}), so the rest of the pass is skipped until the next run", pass,
					e.getClass().getSimpleName());
				return total;
			}
			if (!batch.isEmpty()) {
				try {
					total += handler.applyAsInt(batch);
				} catch (final AccessRefusedProblem refusal) {
					failures++;
					LOG.error("A call in the nightly check's pass over {} was refused ({}), so the rest of the pass is skipped until the next run", pass,
						refusal.getDetail());
					return total;
				} catch (final RuntimeException e) {
					failed(pass, "batch", e);
				}
				afterKey = keyOf.apply(batch.getLast());
			}
		} while (batch.size() == batchSize);
		return total;
	}

	/**
	 * Counts and logs a part of a pass that failed and is skipped, while the rest of the pass goes on.
	 *
	 * @param pass    what the pass goes through
	 * @param part    what failed, such as "batch" or "customer"
	 * @param failure the failure
	 */
	void failed(final String pass, final String part, final RuntimeException failure) {
		failures++;
		LOG.warn("A {} in the nightly check's pass over {} failed ({}) and is skipped until the next run", part, pass,
			failure instanceof final ClientProblem problem ? problem.getDetail() : failure.getClass().getSimpleName());
	}

	/**
	 * Counts and logs a customer or a person that failed on its own and is skipped, and keeps its partyId for
	 * {@link #summary()}. The masking of personal data shortens the partyId in the logged line.
	 *
	 * @param pass    what the pass goes through
	 * @param part    what failed, such as "customer"
	 * @param partyId the partyId of what failed
	 * @param failure the failure
	 */
	void failed(final String pass, final String part, final String partyId, final RuntimeException failure) {
		failed(pass, part + " (partyId " + partyId + ")", failure);
		failedPartyIds.add(partyId);
	}

	/**
	 * Takes one of the run's {@value #MAXIMUM_SPLITS} splits of a call that was answered with 400, so that a cause that
	 * concerns every call does not multiply the calls.
	 *
	 * @return true if the call may be split
	 */
	boolean takeSplit() {
		return splits++ < MAXIMUM_SPLITS;
	}

	/**
	 * @return the number of batches, and of other parts of a pass, that failed, could not be read or were refused
	 */
	int failures() {
		return failures;
	}

	/**
	 * @return the number of failures, with the first {@value #MAXIMUM_PARTY_IDS} partyIds that failed on their own
	 */
	String summary() {
		final var summary = "Failures in the nightly check: " + failures + ". What failed is tried again in the next run";
		if (failedPartyIds.isEmpty()) {
			return summary;
		}
		final var more = failedPartyIds.size() - MAXIMUM_PARTY_IDS;
		return summary + ". Failed partyIds: " + failedPartyIds.stream().limit(MAXIMUM_PARTY_IDS).collect(joining(", ")) + (more > 0 ? " and " + more + " more" : "");
	}

	/**
	 * Reads the batch of a pass that comes after a key.
	 */
	@FunctionalInterface
	interface BatchReader<T> {

		List<T> read(String afterKey, Limit limit);
	}
}
