package se.sundsvall.partyoverview;

import java.util.Map;
import org.opensearch.testcontainers.OpenSearchContainer;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Starts the OpenSearch container that the integration tests index into, and gives its address to Hibernate Search as
 * {@code spring.jpa.properties.hibernate.search.backend.uris}.
 * <p>
 * Registered in META-INF/spring.factories, so that it runs for every application context of the integration tests,
 * but it only starts the container for a context that turns the search on and has not given an address of its own.
 * The container is started once and shared by the contexts of the run. It has
 * {@code indices.query.bool.max_clause_count} as the containers of the environments (T2).
 */
public class OpenSearchContainerEnvironmentPostProcessor implements EnvironmentPostProcessor {

	/** The same version as the environments' containers and {@code backend.version} (§12). */
	public static final String IMAGE = "opensearchproject/opensearch:3.6.0";

	private static final String SEARCH_ENABLED = "spring.jpa.properties.hibernate.search.enabled";
	private static final String URIS = "spring.jpa.properties.hibernate.search.backend.uris";
	private static final OpenSearchContainer<?> CONTAINER = new OpenSearchContainer<>(IMAGE)
		.withEnv("OPENSEARCH_JAVA_OPTS", "-Xms512m -Xmx512m")
		.withEnv("indices.query.bool.max_clause_count", "4096");

	@Override
	public void postProcessEnvironment(final ConfigurableEnvironment environment, final SpringApplication application) {
		if (!environment.getProperty(SEARCH_ENABLED, Boolean.class, false) || environment.containsProperty(URIS)) {
			return;
		}
		CONTAINER.start();
		environment.getPropertySources().addFirst(new MapPropertySource("openSearchContainer", Map.of(URIS, uris())));
	}

	/**
	 * Starts the container if it is not running.
	 *
	 * @return the container's address, such as {@code http://localhost:32768}
	 */
	public static String uris() {
		CONTAINER.start();
		return CONTAINER.getHttpHostAddress();
	}
}
