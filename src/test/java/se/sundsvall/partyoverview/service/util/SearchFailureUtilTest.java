package se.sundsvall.partyoverview.service.util;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.util.stream.Stream;
import org.hibernate.TransactionException;
import org.hibernate.search.util.common.SearchException;
import org.hibernate.search.util.common.SearchTimeoutException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.orm.jpa.JpaSystemException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class SearchFailureUtilTest {

	private static final String REJECTED_ITEM = """
		HSEARCH400008: Elasticsearch bulked request failed: Elasticsearch response indicates a failure.
		Request metadata: {"index":{"_index":"customer-write","_id":"c1"}}Response: {"index":{"_index":"customer-000001","_id":"c1","status":400,\
		"error":{"type":"document_parsing_exception","reason":"[1:42] failed to parse field [contacts_ns_a] of type [integer] in document with id 'c1'. \
		Preview of field's value: 'Kalle Kontakt'","caused_by":{"type":"number_format_exception","reason":"For input string: \\"Kalle Kontakt\\""}}}}""";

	private static Stream<Arguments> failures() {
		return Stream.of(
			arguments("a document that is rejected", new SearchException(REJECTED_ITEM), false),
			arguments("a document whose bulk item is refused for too many requests", new SearchException(REJECTED_ITEM.replace("\"status\":400", "\"status\":429")), true),
			arguments("a bulk item that fails in OpenSearch", new SearchException(REJECTED_ITEM.replace("\"status\":400", "\"status\":503")), true),
			arguments("a request that times out in OpenSearch", new SearchException(REJECTED_ITEM.replace("\"status\":400", "\"status\":408")), true),
			arguments("a cluster block", new SearchException("""
				HSEARCH400007: Elasticsearch request failed: blocked
				Request: POST /_bulk with parameters {}
				Response: 403 'Forbidden' from 'localhost:9200' with body {"error":{"type":"cluster_block_exception","reason":"blocked"},"status":403}"""), true),
			arguments("a request that fails in OpenSearch", new SearchException("""
				HSEARCH400007: Elasticsearch request failed: failure
				Request: POST /_bulk with parameters {}
				Response: 502 'Bad Gateway' from 'localhost:9200' with body """), true),
			arguments("a document in an index that is missing", new SearchException(REJECTED_ITEM
				.replace("\"status\":400", "\"status\":404").replace("document_parsing_exception", "index_not_found_exception")), true),
			arguments("a request that OpenSearch refuses, whatever the request says", new SearchException("""
				HSEARCH400007: Elasticsearch request failed: refused
				Request: POST /_bulk with parameters {} and body {"status": 500, "type": "cluster_block_exception"}
				Response: 400 'Bad Request' from 'localhost:9200' with body {"error":{"type":"illegal_argument_exception"},"status":400}"""), false),
			arguments("a request that times out", new SearchException("HSEARCH400590: Request execution exceeded the timeout of 10s"), true),
			arguments("an OpenSearch that cannot be reached", new SearchException("HSEARCH400588: Call to the bulk REST API failed", new ConnectException("Connection refused")), true),
			arguments("a database that fails transiently", new IllegalStateException("wrapped", new QueryTimeoutException("timeout")), true),
			arguments("a database that cannot be reached", new IllegalStateException("wrapped", new SQLTransientConnectionException("down")), true),
			arguments("a connection that is lost before the rollback", new JpaSystemException(new TransactionException("Unable to rollback against JDBC Connection",
				new SQLException("Connection is closed"))), true),
			arguments("an outage among the suppressed failures", suppressing(new IOException("reset")), true),
			arguments("a document that cannot be built", new IllegalArgumentException("A namespace that is not 2 to 32 letters"), false));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("failures")
	void tellsAnOutageFromADocumentsOwnFailure(final String description, final Throwable failure, final boolean outage) {
		assertThat(SearchFailureUtil.isOutage(failure)).as(description).isEqualTo(outage);
	}

	private static Stream<Arguments> searchFailures() {
		final var request = "Request: POST /customer-read/_search with parameters {} and 1 objects in payload: '{\"query\":\"HSEARCH400590 too_many_clauses status 400\"}'\n";
		return Stream.of(
			arguments("a search that was given up", new SearchTimeoutException("HSEARCH400590: Request execution exceeded the timeout of 5s. " + request), true, false),
			arguments("a timeout as the cause", new SearchException("HSEARCH400007: Elasticsearch request failed", new SearchTimeoutException("timed out")), true, false),
			arguments("a socket that timed out first", new SearchException("HSEARCH400007: Elasticsearch request failed", new SocketTimeoutException("5,000 milliseconds timeout")),
				true, false),
			arguments("a timeout in OpenSearch", new SearchException("HSEARCH400010: Elasticsearch response indicates a timeout (HTTP status 408)"), true, false),
			arguments("too many nested clauses", new SearchException("HSEARCH400007: Elasticsearch request failed\n" + request + """
				Response: 500 'Internal Server Error' from 'localhost:9200' with body {"error":{"root_cause":[{"type":"too_many_nested_clauses"}],\
				"type":"search_phase_execution_exception"},"status":500}"""), false, true),
			arguments("too many clauses", new SearchException("HSEARCH400007: Elasticsearch request failed\n" + request + """
				Response: 500 'Internal Server Error' from 'localhost:9200' with body {"error":{"type":"too_many_clauses"},"status":500}"""), false, true),
			arguments("a query that OpenSearch refuses", new SearchException("HSEARCH400007: Elasticsearch request failed\n" + request + """
				Response: 400 'Bad Request' from 'localhost:9200' with body {"error":{"type":"illegal_argument_exception"},"status":400}"""), false, true),
			arguments("a server error, whatever the query says", new SearchException("HSEARCH400007: Elasticsearch request failed: HSEARCH400590\n" + request + """
				Response: 503 'Service Unavailable' from 'localhost:9200' with body """), false, false),
			arguments("an OpenSearch that cannot be reached", new SearchException("HSEARCH400007: Elasticsearch request failed", new ConnectException("Connection refused")),
				false, false),
			arguments("a failure without a message", new IllegalStateException(), false, false));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("searchFailures")
	void tellsATimeoutAndARefusedQueryFromOtherFailures(final String description, final Throwable failure, final boolean timeout, final boolean refused) {
		assertThat(SearchFailureUtil.isTimeout(failure)).as(description).isEqualTo(timeout);
		assertThat(SearchFailureUtil.isRefusedQuery(failure)).as(description).isEqualTo(refused);
	}

	@Test
	void describesOnlyTheCodeThatStartsAMessage() {
		final var failure = new SearchException("HSEARCH400007: Elasticsearch request failed: HSEARCH199001\nRequest: {\"query\":\"HSEARCH199001\"}",
			new IllegalArgumentException("Connection reset by HSEARCH400590"));

		assertThat(SearchFailureUtil.describe(failure)).isEqualTo("SearchException, HSEARCH400007, IllegalArgumentException");
		assertThat(SearchFailureUtil.isTimeout(failure)).isFalse();
		assertThat(SearchFailureUtil.isOutage(failure)).isFalse();
	}

	@Test
	void describesAFailureWithoutTheDocumentsValues() {
		final var description = SearchFailureUtil.describe(new IllegalStateException("outer", new SearchException(REJECTED_ITEM)));

		assertThat(description).isEqualTo("IllegalStateException, SearchException, HSEARCH400008, status 400, document_parsing_exception, number_format_exception");
	}

	@Test
	void describesAFailureWithoutAMessage() {
		assertThat(SearchFailureUtil.describe(new NullPointerException())).isEqualTo("NullPointerException");
	}

	@Test
	void readsEachFailureOfACircleOnce() {
		final var first = new IllegalStateException("first");
		final var second = new IllegalArgumentException("second", first);
		first.initCause(second);

		assertThat(SearchFailureUtil.isOutage(first)).isFalse();
		assertThat(SearchFailureUtil.describe(first)).isEqualTo("IllegalStateException, IllegalArgumentException");
	}

	private static Throwable suppressing(final Throwable suppressed) {
		final var failure = new SearchException("HSEARCH400008: failed");
		failure.addSuppressed(suppressed);
		return failure;
	}
}
