package se.sundsvall.partyoverview.service.search;

import jakarta.persistence.EntityManagerFactory;
import java.io.IOException;
import java.time.Duration;
import org.hibernate.search.mapper.orm.Search;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.db.search.OpenSearchClient;
import se.sundsvall.partyoverview.integration.db.search.SearchMappingState;
import se.sundsvall.partyoverview.service.util.InterruptUtil;
import se.sundsvall.partyoverview.service.util.SearchFailureUtil;

/**
 * Brings the mapping of the search index up to date once the service has started (§6.2). A missing index is left to the
 * reindexing, which fills it from the database, so that the health of the search shows it as missing.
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
	private final OpenSearchClient openSearchClient;
	private final SearchAvailability searchAvailability;
	private final SearchMappingState searchMappingState;
	private final Duration pauseBetweenAttempts;

	@Autowired
	public SearchSchemaInitializer(final EntityManagerFactory entityManagerFactory, final OpenSearchClient openSearchClient, final SearchAvailability searchAvailability,
		final SearchMappingState searchMappingState) {
		this(entityManagerFactory, openSearchClient, searchAvailability, searchMappingState, PAUSE_BETWEEN_ATTEMPTS);
	}

	SearchSchemaInitializer(final EntityManagerFactory entityManagerFactory, final OpenSearchClient openSearchClient, final SearchAvailability searchAvailability,
		final SearchMappingState searchMappingState, final Duration pauseBetweenAttempts) {
		this.entityManagerFactory = entityManagerFactory;
		this.openSearchClient = openSearchClient;
		this.searchAvailability = searchAvailability;
		this.searchMappingState = searchMappingState;
		this.pauseBetweenAttempts = pauseBetweenAttempts;
	}

	@EventListener(ApplicationReadyEvent.class)
	public void onApplicationReady() {
		if (searchAvailability.isEnabled()) {
			Thread.ofVirtual().name("search-schema").start(this::updateSchema);
		}
	}

	/**
	 * Brings the mapping of the index up to date if the index exists, with up to {@value #ATTEMPTS} attempts while
	 * OpenSearch cannot be used, as {@link SearchFailureUtil#isOutage} tells it. An update that fails is recorded in
	 * {@link SearchMappingState}, which the health of the search shows.
	 *
	 * @return true if the index exists and its mapping is up to date
	 */
	boolean updateSchema() {
		for (var attempt = 1; attempt <= ATTEMPTS; attempt++) {
			try {
				if (!openSearchClient.indexExists()) {
					LOG.warn("The search index is missing, and a reindexing creates it");
					return false;
				}
				Search.mapping(entityManagerFactory).scope(Object.class).schemaManager().createOrUpdate();
				LOG.info("The mapping of the search index is up to date");
				return true;
			} catch (final IOException | RuntimeException e) {
				final var description = SearchFailureUtil.describe(e);
				if (!SearchFailureUtil.isOutage(e)) {
					searchMappingState.updateFailed();
					LOG.error("The mapping of the search index could not be updated ({}). A reindexing creates the index anew", description);
					return false;
				}
				if (attempt == ATTEMPTS) {
					searchMappingState.updateFailed();
					LOG.error("The mapping of the search index could not be updated in {} attempts ({}). A reindexing creates the index anew", ATTEMPTS, description);
					return false;
				}
				LOG.warn("The mapping of the search index could not be updated in attempt {} of {} ({}), and is tried again in {}", attempt, ATTEMPTS, description,
					pauseBetweenAttempts);
				if (!InterruptUtil.pause(pauseBetweenAttempts)) {
					return false;
				}
			}
		}
		return false;
	}
}
