package se.sundsvall.partyoverview.service.util;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.sql.SQLNonTransientConnectionException;
import java.sql.SQLRecoverableException;
import java.sql.SQLTransientException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.hibernate.TransactionException;
import org.hibernate.exception.JDBCConnectionException;
import org.hibernate.exception.LockAcquisitionException;
import org.hibernate.search.util.common.SearchTimeoutException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.transaction.CannotCreateTransactionException;

/**
 * Tells a failure to write to the search index that is an outage, after which the same write may succeed, from one
 * that is the document's own, and a failure to search the index that is a timeout or a refused query from an outage
 * (§6.2).
 * <p>
 * An outage is an OpenSearch that cannot be reached, a timeout, a 5xx, a 429, a {@code cluster_block_exception} or an
 * {@code index_not_found_exception}, also for a single document in a bulk request, and a database that cannot be
 * reached or fails transiently, also when a transaction cannot be ended. Anything else, such as a mapping error or an
 * exception while the document is built, is the document's own.
 * <p>
 * Hibernate Search writes the request and OpenSearch's answer in its messages. The request holds the document or the
 * query, and the answer can quote a value of either. Only the status codes, the error types and Hibernate Search's
 * message codes are therefore read from the answer, and {@link #describe} gives nothing else.
 */
public final class SearchFailureUtil {

	private static final Pattern RESPONSE_STATUS = Pattern.compile("^(\\d{3}) '");
	private static final Pattern ITEM_STATUS = Pattern.compile("\"status\"\\s*+:\\s*+(\\d{3})");
	private static final Pattern ERROR_TYPE = Pattern.compile("\"type\"\\s*+:\\s*+\"(\\w++)\"");
	private static final Pattern MESSAGE_CODE = Pattern.compile("^HSEARCH\\d{6}");
	private static final String RESPONSE = "Response: ";
	private static final Set<String> OUTAGE_ERROR_TYPES = Set.of(
		"cluster_block_exception", // e.g. a full disk, which makes OpenSearch refuse writes
		"index_not_found_exception"); // the index is gone, and a reindexing creates it
	private static final Set<String> TIMEOUT_CODES = Set.of(
		"HSEARCH400590", // the request took longer than the request timeout
		"HSEARCH400010"); // OpenSearch answered 408
	private static final Set<String> TOO_MANY_CLAUSES = Set.of("too_many_clauses", "too_many_nested_clauses");
	private static final int BAD_REQUEST = 400;
	private static final int TOO_MANY_REQUESTS = 429;
	private static final int REQUEST_TIMEOUT = 408;
	private static final int SERVER_ERROR = 500;
	private static final List<Class<? extends Throwable>> OUTAGES = List.of(
		IOException.class,
		TransientDataAccessException.class,
		DataAccessResourceFailureException.class,
		CannotCreateTransactionException.class,
		SQLTransientException.class,
		SQLRecoverableException.class,
		SQLNonTransientConnectionException.class,
		JDBCConnectionException.class,
		LockAcquisitionException.class,
		TransactionException.class);

	private SearchFailureUtil() {}

	/**
	 * @param  failure a failure to write to the search index
	 * @return         true if the failure, or any of its causes or suppressed exceptions, is an outage
	 */
	public static boolean isOutage(final Throwable failure) {
		for (final var throwable : chain(failure)) {
			if (OUTAGES.stream().anyMatch(type -> type.isInstance(throwable))) {
				return true;
			}
			final var message = throwable.getMessage();
			if (message != null && (isTimeoutCode(message) || errorTypes(message).anyMatch(OUTAGE_ERROR_TYPES::contains)
				|| statuses(message).stream().anyMatch(SearchFailureUtil::isOutageStatus))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * @param  failure a failure to search the index
	 * @return         true if the search was given up because OpenSearch had not answered in time, or OpenSearch answered
	 *                 that it timed out
	 */
	public static boolean isTimeout(final Throwable failure) {
		// Hibernate Search gives the request's socket the same timeout as the search, and either can fire first
		return chain(failure).stream().anyMatch(throwable -> throwable instanceof SearchTimeoutException || throwable instanceof SocketTimeoutException
			|| throwable.getMessage() != null && isTimeoutCode(throwable.getMessage()));
	}

	/**
	 * @param  failure a failure to search the index
	 * @return         true if OpenSearch refused the query for its form: it answered 400, or it had too many clauses,
	 *                 which OpenSearch can answer with 500
	 */
	public static boolean isRefusedQuery(final Throwable failure) {
		return chain(failure).stream()
			.map(Throwable::getMessage)
			.filter(Objects::nonNull)
			.anyMatch(message -> errorTypes(message).anyMatch(TOO_MANY_CLAUSES::contains) || statuses(message).contains(BAD_REQUEST));
	}

	/**
	 * @param  failure a failure to write to or search the index
	 * @return         the exception types, Hibernate Search's message codes, OpenSearch's status codes and error types of
	 *                 the failure and its causes, without any value from the document or the query
	 */
	public static String describe(final Throwable failure) {
		final var parts = new LinkedHashSet<String>();
		for (final var throwable : chain(failure)) {
			parts.add(throwable.getClass().getSimpleName());
			final var message = throwable.getMessage();
			if (message != null) {
				code(message).ifPresent(parts::add);
				statuses(message).forEach(status -> parts.add("status " + status));
				errorTypes(message).forEach(parts::add);
			}
		}
		return String.join(", ", parts);
	}

	/**
	 * Hibernate Search's code of the message, which starts it, such as {@code HSEARCH400590}. A code further on can be
	 * part of the request, with the document or the query.
	 *
	 * @return the code, or empty when the message does not start with one
	 */
	private static Optional<String> code(final String message) {
		final var code = MESSAGE_CODE.matcher(message);
		return code.find() ? Optional.of(code.group()) : Optional.empty();
	}

	private static boolean isTimeoutCode(final String message) {
		return code(message).filter(TIMEOUT_CODES::contains).isPresent();
	}

	private static boolean isOutageStatus(final int status) {
		return status >= SERVER_ERROR || status == TOO_MANY_REQUESTS || status == REQUEST_TIMEOUT;
	}

	/**
	 * The error types in OpenSearch's answer, such as {@code cluster_block_exception}.
	 */
	private static Stream<String> errorTypes(final String message) {
		return ERROR_TYPE.matcher(response(message)).results().map(type -> type.group(1));
	}

	/**
	 * The status codes in OpenSearch's answer: the status of the response, or of the documents in a bulk response.
	 */
	private static List<Integer> statuses(final String message) {
		final var response = response(message);
		final var statuses = new ArrayList<Integer>();
		RESPONSE_STATUS.matcher(response).results().forEach(status -> statuses.add(Integer.parseInt(status.group(1))));
		ITEM_STATUS.matcher(response).results().forEach(status -> statuses.add(Integer.parseInt(status.group(1))));
		return statuses;
	}

	/**
	 * The part of a Hibernate Search message that is OpenSearch's answer, so that nothing is read from the request.
	 */
	private static String response(final String message) {
		final var start = message.indexOf(RESPONSE);
		return start < 0 ? "" : message.substring(start + RESPONSE.length());
	}

	/**
	 * The failure, its causes and their suppressed exceptions, each once.
	 */
	private static List<Throwable> chain(final Throwable failure) {
		final var seen = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
		final var pending = new ArrayDeque<Throwable>();
		final var chain = new ArrayList<Throwable>();
		pending.add(failure);
		while (!pending.isEmpty()) {
			final var throwable = pending.poll();
			if (seen.add(throwable)) {
				chain.add(throwable);
				if (throwable.getCause() != null) {
					pending.add(throwable.getCause());
				}
				pending.addAll(List.of(throwable.getSuppressed()));
			}
		}
		return chain;
	}
}
