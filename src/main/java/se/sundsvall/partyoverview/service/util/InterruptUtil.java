package se.sundsvall.partyoverview.service.util;

import java.time.Duration;

/**
 * Handles the interrupt of the threads that write to the search index.
 */
public final class InterruptUtil {

	private InterruptUtil() {}

	/**
	 * Sleeps, and keeps the thread's interrupt when it is interrupted.
	 *
	 * @param  duration how long to sleep
	 * @return          false if the thread was interrupted
	 */
	public static boolean pause(final Duration duration) {
		try {
			Thread.sleep(duration);
			return true;
		} catch (final InterruptedException _) {
			Thread.currentThread().interrupt();
			return false;
		}
	}

	/**
	 * Runs database work with the thread's interrupt cleared, since a virtual thread that is interrupted gets its database
	 * socket closed, and restores the interrupt afterwards, also when the work fails.
	 *
	 * @param work the work
	 */
	public static void runWithoutInterrupt(final Runnable work) {
		final var interrupted = Thread.interrupted();
		try {
			work.run();
		} finally {
			if (interrupted) {
				Thread.currentThread().interrupt();
			}
		}
	}
}
