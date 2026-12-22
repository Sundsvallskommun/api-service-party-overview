package se.sundsvall.partyoverview.service.search;

import jakarta.persistence.EntityManagerFactory;
import java.io.IOException;
import java.net.ConnectException;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import org.hibernate.search.mapper.orm.Search;
import org.hibernate.search.mapper.orm.mapping.SearchMapping;
import org.hibernate.search.mapper.orm.schema.management.SearchSchemaManager;
import org.hibernate.search.util.common.SearchException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import se.sundsvall.partyoverview.integration.db.search.OpenSearchClient;
import se.sundsvall.partyoverview.integration.db.search.SearchMappingState;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SearchSchemaInitializerTest {

	@Mock
	private EntityManagerFactory entityManagerFactory;

	@Mock
	private OpenSearchClient openSearchClient;

	@Mock
	private SearchAvailability availability;

	@Mock
	private SearchMappingState mappingState;

	private SearchSchemaManager schemaManager;

	private MockedStatic<Search> search;

	private SearchSchemaInitializer initializer;

	@BeforeEach
	void setup() throws IOException {
		final var mapping = mock(SearchMapping.class, RETURNS_DEEP_STUBS);
		schemaManager = mock(SearchSchemaManager.class);
		search = mockStatic(Search.class);
		search.when(() -> Search.mapping(entityManagerFactory)).thenReturn(mapping);
		when(mapping.scope(Object.class).schemaManager()).thenReturn(schemaManager);
		when(openSearchClient.indexExists()).thenReturn(true);
		initializer = new SearchSchemaInitializer(entityManagerFactory, openSearchClient, availability, mappingState, Duration.ZERO);
	}

	@AfterEach
	void tearDown() {
		search.close();
	}

	@Test
	void updatesTheMappingOfTheIndex() {
		assertThat(initializer.updateSchema()).isTrue();

		verify(schemaManager).createOrUpdate();
	}

	@Test
	void leavesAMissingIndexToTheReindexing() throws IOException {
		when(openSearchClient.indexExists()).thenReturn(false);

		assertThat(initializer.updateSchema()).isFalse();

		verify(schemaManager, never()).createOrUpdate();
		verifyNoInteractions(mappingState);
	}

	@Test
	void triesAgainWhileOpenSearchIsNotThere() throws IOException {
		when(openSearchClient.indexExists()).thenThrow(new ConnectException("Connection refused")).thenReturn(true);
		doThrow(new SearchException("HSEARCH400590: timeout"))
			.doNothing()
			.when(schemaManager).createOrUpdate();

		assertThat(initializer.updateSchema()).isTrue();

		verify(openSearchClient, times(3)).indexExists();
		verify(schemaManager, times(2)).createOrUpdate();
		verifyNoInteractions(mappingState);
	}

	@Test
	void givesUpAfterTheLastAttempt() {
		doThrow(new SearchException("HSEARCH400588: Call failed", new ConnectException("Connection refused"))).when(schemaManager).createOrUpdate();

		assertThat(initializer.updateSchema()).isFalse();

		verify(schemaManager, times(SearchSchemaInitializer.ATTEMPTS)).createOrUpdate();
		verify(mappingState).updateFailed();
	}

	@Test
	void doesNotTryAgainWhenOpenSearchRefusesTheMapping() {
		doThrow(new IllegalStateException("wrapped", new SearchException("""
			HSEARCH400007: Elasticsearch request failed
			Request: PUT /customer-000001/_mapping
			Response: 400 'Bad Request' from 'localhost:9200' with body {"error":{"type":"illegal_argument_exception"}}""")))
			.when(schemaManager).createOrUpdate();

		assertThat(initializer.updateSchema()).isFalse();

		verify(schemaManager).createOrUpdate();
		verify(mappingState).updateFailed();
	}

	@Test
	void stopsWhenInterruptedBetweenTheAttempts() {
		final var pausing = new SearchSchemaInitializer(entityManagerFactory, openSearchClient, availability, mappingState, Duration.ofSeconds(10));
		doThrow(new SearchException("HSEARCH400588: Call failed", new ConnectException("Connection refused"))).when(schemaManager).createOrUpdate();
		Thread.currentThread().interrupt();

		assertThat(pausing.updateSchema()).isFalse();

		assertThat(Thread.interrupted()).isTrue();
		verifyNoInteractions(mappingState);
		verify(schemaManager).createOrUpdate();
	}

	@Test
	void doesNothingAtTheStartWhenTheSearchIsTurnedOff() {
		initializer.onApplicationReady();

		verify(availability).isEnabled();
		search.verifyNoInteractions();
	}

	@Test
	void updatesTheIndexOnAThreadOfItsOwnAtTheStart() {
		when(availability.isEnabled()).thenReturn(true);
		final var spied = spy(initializer);
		final var thread = new CompletableFuture<Thread>();
		doAnswer(_ -> thread.complete(Thread.currentThread())).when(spied).updateSchema();

		spied.onApplicationReady();

		assertThat(thread).succeedsWithin(Duration.ofSeconds(5)).satisfies(started -> {
			assertThat(started.isVirtual()).isTrue();
			assertThat(started.getName()).isEqualTo("search-schema");
		});
	}
}
