package se.sundsvall.partyoverview.service.search;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.io.IOException;
import java.net.ConnectException;
import java.util.List;
import org.hibernate.search.mapper.orm.Search;
import org.hibernate.search.mapper.orm.session.SearchSession;
import org.hibernate.search.mapper.orm.work.SearchIndexingPlan;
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
import org.springframework.transaction.PlatformTransactionManager;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.search.OpenSearchClient;
import se.sundsvall.partyoverview.service.search.exception.SearchIndexOutageException;
import se.sundsvall.partyoverview.service.search.exception.SearchIndexRejectedException;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SearchIndexWriterTest {

	private static final String REJECTED = """
		HSEARCH400008: Elasticsearch bulked request failed
		Request metadata: {}Response: {"index":{"status":400,"error":{"type":"document_parsing_exception","reason":"Preview of field's value: 'Anna'"}}}""";

	private static final List<String> ONE_CUSTOMER = List.of("a");

	@Mock
	private EntityManager entityManager;

	@Mock
	private OpenSearchClient openSearchClient;

	@Mock
	private PlatformTransactionManager transactionManager;

	@Mock
	private SearchSession session;

	@Mock
	private SearchIndexingPlan plan;

	@Mock
	private TypedQuery<CustomerEntity> query;

	private MockedStatic<Search> search;

	private SearchIndexWriter writer;

	@BeforeEach
	void setup() throws IOException {
		search = mockStatic(Search.class);
		search.when(() -> Search.session(entityManager)).thenReturn(session);
		when(session.indexingPlan()).thenReturn(plan);
		when(entityManager.createQuery(anyString(), eq(CustomerEntity.class))).thenReturn(query);
		when(query.setParameter(anyString(), any())).thenReturn(query);
		when(openSearchClient.indexExists()).thenReturn(true);
		writer = new SearchIndexWriter(entityManager, openSearchClient, transactionManager);
	}

	@AfterEach
	void tearDown() {
		search.close();
	}

	@Test
	void addsTheCustomersThatExistAndPurgesTheOthers() {
		final var customer = CustomerEntity.create().withId("a");
		when(query.getResultList()).thenReturn(List.of(customer));

		writer.write(List.of("a", "b"));

		final var order = inOrder(session, plan, transactionManager);
		order.verify(transactionManager).getTransaction(any());
		order.verify(session).indexingPlanSynchronizationStrategy(any());
		order.verify(plan).addOrUpdate(customer);
		order.verify(plan).purge(CustomerEntity.class, "b", null);
		order.verify(plan).execute();
		order.verify(transactionManager).commit(any());
		verify(query).setParameter("ids", List.of("a", "b"));
	}

	@Test
	void aRejectedDocumentIsTheDocumentsOwnFailure() {
		when(query.getResultList()).thenReturn(List.of());
		doThrow(new SearchException(REJECTED)).when(plan).execute();

		assertThatExceptionOfType(SearchIndexRejectedException.class).isThrownBy(() -> writer.write(ONE_CUSTOMER))
			.withMessage("A document could not be written to the search index: SearchException, HSEARCH400008, status 400, document_parsing_exception")
			.withNoCause();
		verify(transactionManager).rollback(any());
	}

	@Test
	void anOpenSearchThatCannotBeReachedIsAnOutage() {
		when(query.getResultList()).thenReturn(List.of());
		doThrow(new SearchException("HSEARCH400588: Call to the bulk REST API failed", new ConnectException("refused"))).when(plan).execute();

		assertThatExceptionOfType(SearchIndexOutageException.class).isThrownBy(() -> writer.write(ONE_CUSTOMER))
			.withMessage("The search index could not be written to: SearchException, HSEARCH400588, ConnectException")
			.withNoCause();
	}

	@Test
	void nothingIsWrittenWhileTheIndexIsMissing() throws IOException {
		when(openSearchClient.indexExists()).thenReturn(false);

		assertThatExceptionOfType(SearchIndexOutageException.class).isThrownBy(() -> writer.write(ONE_CUSTOMER))
			.withMessageEndingWith(SearchIndexWriter.INDEX_MISSING);
		verifyNoInteractions(transactionManager, session);
	}

	@Test
	void anIndexThatCannotBeCheckedIsAnOutage() throws IOException {
		when(openSearchClient.indexExists()).thenThrow(new ConnectException("refused"));

		assertThatExceptionOfType(SearchIndexOutageException.class).isThrownBy(() -> writer.write(ONE_CUSTOMER))
			.withMessageEndingWith("ConnectException");
		verifyNoInteractions(transactionManager, session);
	}
}
