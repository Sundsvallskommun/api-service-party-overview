package se.sundsvall.partyoverview.service.protection;

import java.util.List;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.partyoverview.integration.exception.AccessRefusedProblem;

/**
 * One run of the nightly check: goes through its passes in batches and counts what failed.
 * <p>
 * Each failure is logged without what it concerns: a 4xx from Citizen or LegalEntity with its detail, which names only
 * the integration and the status, and any other failure only by its class, since its message can hold a partyId.
 */
final class RefreshRun {

	private static final Logger LOG = LoggerFactory.getLogger(RefreshRun.class);

	private final int batchSize;
	private int failures;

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
	 * @return the number of batches, and of other parts of a pass, that failed, could not be read or were refused
	 */
	int failures() {
		return failures;
	}

	/**
	 * Reads the batch of a pass that comes after a key.
	 */
	@FunctionalInterface
	interface BatchReader<T> {

		List<T> read(String afterKey, Limit limit);
	}
}
