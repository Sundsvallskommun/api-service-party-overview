package se.sundsvall.partyoverview.service.protection;

import java.util.Map;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Counts, per integration, what a pass of the nightly check left as it is because the integration did not answer.
 */
final class UnansweredLookups {

	private static final Logger LOG = LoggerFactory.getLogger(UnansweredLookups.class);

	private final Map<String, Integer> counts = new TreeMap<>();

	void add(final String integration) {
		add(integration, 1);
	}

	void add(final String integration, final int concerned) {
		counts.merge(integration, concerned, Integer::sum);
	}

	/**
	 * Logs one WARN per integration that did not answer, without partyIds.
	 *
	 * @param pass what the pass goes through
	 */
	void log(final String pass) {
		counts.forEach((integration, count) -> LOG.warn("{} did not answer in the nightly check's pass over {}. Lookups concerned: {}. "
			+ "They are made again in the next run", integration, pass, count));
	}
}
