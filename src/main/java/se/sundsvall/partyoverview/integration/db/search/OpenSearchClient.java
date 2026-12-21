package se.sundsvall.partyoverview.integration.db.search;

import jakarta.persistence.EntityManagerFactory;
import java.io.IOException;
import org.elasticsearch.client.Request;
import org.elasticsearch.client.ResponseException;
import org.elasticsearch.client.RestClient;
import org.hibernate.search.backend.elasticsearch.ElasticsearchBackend;
import org.hibernate.search.backend.elasticsearch.index.ElasticsearchIndexManager;
import org.hibernate.search.mapper.orm.Search;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;

/**
 * The OpenSearch cluster behind the search index, for the requests that Hibernate Search's DSL has no counterpart for.
 * Must only be used when the search is turned on, since Hibernate Search does not start otherwise.
 */
@Component
public class OpenSearchClient {

	private static final int NOT_FOUND = 404;

	private final EntityManagerFactory entityManagerFactory;

	public OpenSearchClient(final EntityManagerFactory entityManagerFactory) {
		this.entityManagerFactory = entityManagerFactory;
	}

	/**
	 * @return the low-level client that Hibernate Search uses, with its address and timeouts
	 */
	public RestClient restClient() {
		return Search.mapping(entityManagerFactory).backend().unwrap(ElasticsearchBackend.class).client(RestClient.class);
	}

	/**
	 * @return the name that the documents are written to, which is an alias of the index that Hibernate Search created
	 */
	private String writeName() {
		return Search.mapping(entityManagerFactory).indexedEntity(CustomerEntity.class).indexManager()
			.unwrap(ElasticsearchIndexManager.class).descriptor().writeName();
	}

	/**
	 * Tells whether the index is there, as the alias that Hibernate Search created it with. An index that OpenSearch
	 * created by itself under the same name, with mappings guessed from a document that was written to it, is not an
	 * alias and counts as missing.
	 *
	 * @return             true if the index's write name exists as an alias
	 * @throws IOException if OpenSearch cannot be reached or answers with another error than 404
	 */
	public boolean indexExists() throws IOException {
		try {
			return restClient().performRequest(new Request("HEAD", "/_alias/" + writeName())).getStatusLine().getStatusCode() != NOT_FOUND;
		} catch (final ResponseException e) {
			if (e.getResponse().getStatusLine().getStatusCode() == NOT_FOUND) {
				return false;
			}
			throw e;
		}
	}
}
