package se.sundsvall.partyoverview.api;

import java.util.ArrayList;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Order;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

/**
 * Checks the sort order of a list and ends it with {@code id}, so that the pages are stable when the sort key is equal.
 */
final class Paging {

	private static final String ID = "id";

	private Paging() {}

	/**
	 * Keeps the requested order by the allowed properties, without ignore case and null handling, and ends it with
	 * {@code id} in the direction of the last property.
	 *
	 * @param  pageable          the requested page and order
	 * @param  allowedProperties the properties the list may be sorted by
	 * @return                   the page, ordered by the requested properties and then by {@code id}
	 * @throws ThrowableProblem  400 for a property that is not allowed, or for a page that starts beyond the largest offset
	 *                           a
	 *                           query takes
	 */
	static Pageable sortedBy(final Pageable pageable, final Set<String> allowedProperties) {
		requireReadableOffset(pageable);
		final var orders = new ArrayList<Order>();
		for (final var order : pageable.getSort()) {
			if (!allowedProperties.contains(order.getProperty())) {
				throw Problem.valueOf(BAD_REQUEST, "The list can only be sorted by " + String.join(", ", allowedProperties.stream().sorted().toList()));
			}
			orders.add(new Order(order.getDirection(), order.getProperty()));
		}
		final var lastDirection = orders.isEmpty() ? Sort.Direction.ASC : orders.getLast().getDirection();
		orders.add(new Order(lastDirection, ID));
		return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(orders));
	}

	/**
	 * Checks that the caller has not asked for an order, for a list whose order is fixed.
	 *
	 * @param  pageable         the requested page
	 * @return                  the page
	 * @throws ThrowableProblem 400 when the page has an order, or starts beyond the largest offset a query takes
	 */
	static Pageable unsorted(final Pageable pageable) {
		requireReadableOffset(pageable);
		if (pageable.getSort().isSorted()) {
			throw Problem.valueOf(BAD_REQUEST, "The list has a fixed order and cannot be sorted");
		}
		return pageable;
	}

	/**
	 * Spring Data passes the offset to the query as an {@code int} and throws for a larger one, which would give 500.
	 */
	private static void requireReadableOffset(final Pageable pageable) {
		if (pageable.isPaged() && pageable.getOffset() > Integer.MAX_VALUE) {
			throw Problem.valueOf(BAD_REQUEST, "The page number times the page size must be at most " + Integer.MAX_VALUE);
		}
	}
}
