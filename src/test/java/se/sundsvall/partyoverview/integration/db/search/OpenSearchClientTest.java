package se.sundsvall.partyoverview.integration.db.search;

import jakarta.persistence.EntityManagerFactory;
import java.io.IOException;
import org.apache.http.StatusLine;
import org.elasticsearch.client.Request;
import org.elasticsearch.client.Response;
import org.elasticsearch.client.ResponseException;
import org.elasticsearch.client.RestClient;
import org.hibernate.search.backend.elasticsearch.ElasticsearchBackend;
import org.hibernate.search.backend.elasticsearch.index.ElasticsearchIndexManager;
import org.hibernate.search.backend.elasticsearch.metamodel.ElasticsearchIndexDescriptor;
import org.hibernate.search.engine.backend.Backend;
import org.hibernate.search.engine.backend.index.IndexManager;
import org.hibernate.search.mapper.orm.Search;
import org.hibernate.search.mapper.orm.entity.SearchIndexedEntity;
import org.hibernate.search.mapper.orm.mapping.SearchMapping;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OpenSearchClientTest {

	@Mock
	private EntityManagerFactory entityManagerFactory;

	@Mock
	private RestClient restClient;

	private MockedStatic<Search> search;

	private OpenSearchClient client;

	@BeforeEach
	void setup() {
		final var mapping = mock(SearchMapping.class);
		final var backend = mock(Backend.class);
		final var elasticsearchBackend = mock(ElasticsearchBackend.class);
		final var indexedEntity = mock(SearchIndexedEntity.class);
		final var indexManager = mock(IndexManager.class);
		final var elasticsearchIndexManager = mock(ElasticsearchIndexManager.class);
		final var descriptor = mock(ElasticsearchIndexDescriptor.class);
		search = mockStatic(Search.class);
		search.when(() -> Search.mapping(entityManagerFactory)).thenReturn(mapping);
		when(mapping.backend()).thenReturn(backend);
		when(backend.unwrap(ElasticsearchBackend.class)).thenReturn(elasticsearchBackend);
		when(elasticsearchBackend.client(RestClient.class)).thenReturn(restClient);
		when(mapping.indexedEntity(CustomerEntity.class)).thenReturn(indexedEntity);
		when(indexedEntity.indexManager()).thenReturn(indexManager);
		when(indexManager.unwrap(ElasticsearchIndexManager.class)).thenReturn(elasticsearchIndexManager);
		when(elasticsearchIndexManager.descriptor()).thenReturn(descriptor);
		when(descriptor.writeName()).thenReturn("customer-write");
		client = new OpenSearchClient(entityManagerFactory);
	}

	@AfterEach
	void tearDown() {
		search.close();
	}

	@Test
	void givesHibernateSearchsClient() {
		assertThat(client.restClient()).isSameAs(restClient);
	}

	@Test
	void theIndexExistsWhenItsWriteNameIsAnAlias() throws IOException {
		final var response = response(200);
		when(restClient.performRequest(any())).thenReturn(response);

		assertThat(client.indexExists()).isTrue();

		final var request = ArgumentCaptor.forClass(Request.class);
		verify(restClient).performRequest(request.capture());
		assertThat(request.getValue().getMethod()).isEqualTo("HEAD");
		assertThat(request.getValue().getEndpoint()).isEqualTo("/_alias/customer-write");
	}

	@Test
	void theIndexIsMissingWhenItsWriteNameIsNoAlias() throws IOException {
		final var response = response(404);
		when(restClient.performRequest(any())).thenReturn(response);

		assertThat(client.indexExists()).isFalse();
	}

	@Test
	void theIndexIsMissingWhenTheClientThrowsNotFound() throws IOException {
		final var exception = responseException(404);
		when(restClient.performRequest(any())).thenThrow(exception);

		assertThat(client.indexExists()).isFalse();
	}

	@Test
	void anotherErrorIsThrown() throws IOException {
		final var exception = responseException(503);
		when(restClient.performRequest(any())).thenThrow(exception);

		assertThatExceptionOfType(ResponseException.class).isThrownBy(client::indexExists).isSameAs(exception);
	}

	private static Response response(final int status) {
		final var response = mock(Response.class);
		final var statusLine = mock(StatusLine.class);
		when(response.getStatusLine()).thenReturn(statusLine);
		when(statusLine.getStatusCode()).thenReturn(status);
		return response;
	}

	private static ResponseException responseException(final int status) {
		final var exception = mock(ResponseException.class);
		final var response = response(status);
		when(exception.getResponse()).thenReturn(response);
		return exception;
	}
}
