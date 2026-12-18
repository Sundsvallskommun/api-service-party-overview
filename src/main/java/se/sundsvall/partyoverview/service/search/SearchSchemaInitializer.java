package se.sundsvall.partyoverview.service.search;

import jakarta.persistence.EntityManagerFactory;
import java.time.Duration;
import org.hibernate.search.mapper.orm.Search;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Creates the search index, or brings its mapping up to date, once the service has started (§6.2).
 * <p>
 * Hibernate Search's own schema management is turned off, since the service would then not start without OpenSearch.
 * This is done afterwards instead, on a thread of its own, with a few attempts while OpenSearch cannot be used, as for
 * an OpenSearch that is starting too. Any other failure is not tried again, such as OpenSearch refusing the mapping for
 * a change that cannot be made in place: a reindexing creates the index anew.
 */
@Component
public class SearchSchemaInitializer {

	static final int ATTEMPTS = 6;
	private static final Duration PAUSE_BETWEEN_ATTEMPTS = Duration.ofSeconds(10);

	private static final Logger LOG = LoggerFactory.getLogger(SearchSchemaInitializer.class);

	private final EntityManagerFactory entityManagerFactory;
	private final SearchAvailability searchAvailability;
	private final Duration pauseBetweenAttempts;

	@Autowired
	public SearchSchemaInitializer(final EntityManagerFactory entityManagerFactory, final SearchAvailability searchAvailability) {
		this(entityManagerFactory, searchAvailability, PAUSE_BETWEEN_ATTEMPTS);
	}

	SearchSchemaInitializer(final EntityManagerFactory entityManagerFactory, final SearchAvailability searchAvailability, final Duration pauseBetweenAttempts) {
		this.entityManagerFactory = entityManagerFactory;
		this.searchAvailability = searchAvailability;
		this.pauseBetweenAttempts = pauseBetweenAttempts;
	}

	@EventListener(ApplicationReadyEvent.class)
	public void onApplicationReady() {
		if (searchAvailability.isEnabled()) {
			Thread.ofVirtual().name("search-schema").start(this::createOrUpdateSchema);
		}
	}

	/**
	 * Creates the index or brings its mapping up to date, with up to {@value #ATTEMPTS} attempts while OpenSearch cannot be
	 * used, as {@link SearchFailures#isOutage} tells it.
	 *
	 * @return true if the index is in place
	 */
	boolean createOrUpdateSchema() {
		for (var attempt = 1; attempt <= ATTEMPTS; attempt++) {
			try {
				Search.mapping(entityManagerFactory).scope(Object.class).schemaManager().createOrUpdate();
				LOG.info("The search index is in place");
				return true;
			} catch (final RuntimeException e) {
				final var description = SearchFailures.describe(e);
				if (!SearchFailures.isOutage(e)) {
					LOG.error("The search index could not be created or updated ({}). A reindexing creates the index anew", description);
					return false;
				}
				if (attempt == ATTEMPTS) {
					LOG.error("The search index could not be created or updated in {} attempts ({}). A reindexing creates it", ATTEMPTS, description);
					return false;
				}
				LOG.warn("The search index could not be created or updated in attempt {} of {} ({}), and is tried again in {}", attempt, ATTEMPTS, description, pauseBetweenAttempts);
				if (!pause()) {
					return false;
				}
			}
		}
		return false;
	}

	/**
	 * @return false if the thread was interrupted
	 */
	private boolean pause() {
		try {
			Thread.sleep(pauseBetweenAttempts);
			return true;
		} catch (final InterruptedException _) {
			Thread.currentThread().interrupt();
			return false;
		}
	}
}
