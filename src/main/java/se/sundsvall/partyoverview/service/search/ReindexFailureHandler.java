package se.sundsvall.partyoverview.service.search;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import org.hibernate.search.mapper.pojo.massindexing.MassIndexingEntityFailureContext;
import org.hibernate.search.mapper.pojo.massindexing.MassIndexingFailureContext;
import org.hibernate.search.mapper.pojo.massindexing.MassIndexingFailureHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import se.sundsvall.partyoverview.service.util.SearchFailureUtil;

/**
 * Takes the failures of a reindexing (§6.2). A customer that cannot be indexed is put in the queue as failed, and does
 * not fail the job. Any other failure, and a customer that fails because OpenSearch or the database cannot be used,
 * fails the job and stops it at once, since MassIndexer would otherwise go on with every customer that is left. Safe
 * for MassIndexer's threads.
 * <p>
 * Only the failures' exception types and codes are logged, since their messages can quote values of the documents.
 */
final class ReindexFailureHandler implements MassIndexingFailureHandler {

	private static final Logger LOG = LoggerFactory.getLogger(ReindexFailureHandler.class);

	private final Consumer<String> markFailed;
	private final Runnable stop;
	private final AtomicBoolean failed = new AtomicBoolean();
	private final AtomicLong failedCustomers = new AtomicLong();
	private boolean stoppable = true;

	/**
	 * @param markFailed puts a customer in the queue as failed, in a transaction of its own
	 * @param stop       stops MassIndexer, at the first failure that fails the job, unless {@link #close} has been called
	 */
	ReindexFailureHandler(final Consumer<String> markFailed, final Runnable stop) {
		this.markFailed = markFailed;
		this.stop = stop;
	}

	@Override
	public void handle(final MassIndexingFailureContext context) {
		fail("The reindexing failed ({})", context.throwable());
	}

	@Override
	public void handle(final MassIndexingEntityFailureContext context) {
		final var references = context.failingEntityReferences();
		if (SearchFailureUtil.isOutage(context.throwable()) || references.isEmpty()) {
			fail("The reindexing failed, since OpenSearch or the database could not be used or a failure named no customer ({})", context.throwable());
			return;
		}
		for (final var reference : references) {
			final var customerId = String.valueOf(reference.id());
			try {
				markFailed.accept(customerId);
				failedCustomers.incrementAndGet();
				if (LOG.isWarnEnabled()) {
					LOG.warn("Customer {} could not be indexed, and is put in the queue as failed ({})", customerId, SearchFailureUtil.describe(context.throwable()));
				}
			} catch (final RuntimeException e) {
				fail("Customer " + customerId + " could not be indexed nor put in the queue as failed ({})", e);
			}
		}
	}

	/**
	 * Ends the stops: called when MassIndexer has returned, so that a failure that comes from one of its threads after
	 * that does not stop what the job does next.
	 */
	synchronized void close() {
		stoppable = false;
	}

	/**
	 * @return true if a failure other than a customer that could not be indexed occurred
	 */
	boolean failed() {
		return failed.get();
	}

	/**
	 * @return the number of customers that could not be indexed and were put in the queue
	 */
	long failedCustomers() {
		return failedCustomers.get();
	}

	/**
	 * Fails the job and stops it, and logs only the first such failure, since an outage fails every batch after it.
	 */
	private void fail(final String message, final Throwable throwable) {
		if (failed.compareAndSet(false, true)) {
			if (LOG.isWarnEnabled()) {
				LOG.warn(message, SearchFailureUtil.describe(throwable));
			}
			stopUnlessClosed();
		}
	}

	private synchronized void stopUnlessClosed() {
		if (stoppable) {
			stop.run();
		}
	}
}
