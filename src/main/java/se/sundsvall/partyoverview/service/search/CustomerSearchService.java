package se.sundsvall.partyoverview.service.search;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.hibernate.search.util.common.SearchException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.api.model.CustomerSearch;
import se.sundsvall.partyoverview.api.model.CustomerSearchHit;
import se.sundsvall.partyoverview.integration.db.CustomerAddressRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerAddressEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.PartyType;
import se.sundsvall.partyoverview.integration.db.model.RegistryPersonEntity;
import se.sundsvall.partyoverview.integration.db.search.CustomerQuery;
import se.sundsvall.partyoverview.integration.db.search.CustomerQuery.Order;
import se.sundsvall.partyoverview.integration.db.search.CustomerQuery.SortKey;
import se.sundsvall.partyoverview.integration.db.search.CustomerSearchIndex;
import se.sundsvall.partyoverview.integration.db.search.CustomerSearchIndex.CustomerHits;
import se.sundsvall.partyoverview.service.ContactReader;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toSet;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.GATEWAY_TIMEOUT;
import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static se.sundsvall.partyoverview.service.mapper.AddressMapper.toAddresses;
import static se.sundsvall.partyoverview.service.mapper.CustomerMapper.toCustomerSearchHit;

/**
 * The free-text search among a municipality's customers in the search index (§6.2).
 * <p>
 * OpenSearch gives the ids of the page's customers, and the hits are then read from the database in a read-only
 * transaction, so that they have the values in the database also when a document is stale, and a customer that has been
 * deleted gives no hit. No database connection is held while OpenSearch answers.
 * <p>
 * The query is never logged, and OpenSearch's messages, which can quote it, are never passed on.
 */
@Service
public class CustomerSearchService {

	/** The most words in a query, so that the query stays within OpenSearch's ceiling on clauses (decision 25b). */
	static final int MAX_WORDS = 10;
	/** The most hits that OpenSearch pages through, its {@code index.max_result_window}. */
	static final int MAX_RESULT_WINDOW = 10_000;
	static final String NAME = "name";
	static final List<Order> RELEVANCE_ORDER = List.of(
		new Order(SortKey.RELEVANCE, Direction.DESC),
		new Order(SortKey.NAME, Direction.ASC),
		new Order(SortKey.ID, Direction.ASC));

	static final String TOO_MANY_WORDS = "The query can have at most " + MAX_WORDS + " words, where a word is a sequence of letters and digits";
	static final String BEYOND_RESULT_WINDOW = "The search pages through at most " + MAX_RESULT_WINDOW + " hits, so the page number times the size, plus the size, must be at most "
		+ MAX_RESULT_WINDOW;
	static final String REFUSED_QUERY = "The search index cannot run the query. Search with fewer words or namespaces";
	static final String TIMED_OUT = "The search index did not answer in time";
	static final String UNAVAILABLE = "The search index cannot be used at the moment";
	static final String FAILED = "The search failed";

	private static final Logger LOG = LoggerFactory.getLogger(CustomerSearchService.class);
	private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]++");
	private static final Pattern PHONE_NUMBER = Pattern.compile("[0-9\\p{javaWhitespace}+()-]++");
	private static final Pattern DIGIT = Pattern.compile("[0-9]");
	private static final Pattern WHITESPACE = Pattern.compile("\\p{javaWhitespace}");

	private final SearchAvailability searchAvailability;
	private final SearchProperties searchProperties;
	private final CustomerSearchIndex customerSearchIndex;
	private final CustomerRepository customerRepository;
	private final CustomerAddressRepository customerAddressRepository;
	private final RegistryPersonRepository registryPersonRepository;
	private final ContactReader contactReader;
	private final TransactionTemplate readOnlyTransaction;

	public CustomerSearchService(final SearchAvailability searchAvailability, final SearchProperties searchProperties, final CustomerSearchIndex customerSearchIndex,
		final CustomerRepository customerRepository, final CustomerAddressRepository customerAddressRepository, final RegistryPersonRepository registryPersonRepository,
		final ContactReader contactReader, final PlatformTransactionManager transactionManager) {
		this.searchAvailability = searchAvailability;
		this.searchProperties = searchProperties;
		this.customerSearchIndex = customerSearchIndex;
		this.customerRepository = customerRepository;
		this.customerAddressRepository = customerAddressRepository;
		this.registryPersonRepository = registryPersonRepository;
		this.contactReader = contactReader;
		this.readOnlyTransaction = new TransactionTemplate(transactionManager);
		this.readOnlyTransaction.setReadOnly(true);
	}

	/**
	 * Searches the municipality's customers. Every word must be found in some field of the customer. The phone fields
	 * are searched too when the query has only digits, white space, {@code +}, {@code -}, {@code (} and {@code )}, with at
	 * least one digit, and the reference fields when it has no white space. Must not be called in a transaction.
	 *
	 * @param  municipalityId   the municipality
	 * @param  search           the query, which is not blank, and the kind of party
	 * @param  namespaces       the namespaces whose contact details, engagements and notes are searched besides the global
	 *                          ones, and whose contact persons count in {@code hasProtectedContacts}, or empty for all
	 * @param  pageable         the page, sorted by {@code name} and {@code id}, or by {@code id} alone for the best
	 *                          matches first, then by name and id
	 * @return                  the page of hits
	 * @throws ThrowableProblem 400 for a query with more than {@value #MAX_WORDS} words, a page beyond
	 *                          {@value #MAX_RESULT_WINDOW} hits and a query that OpenSearch refuses, 503 when the search is
	 *                          turned off or OpenSearch cannot be used, 504 when OpenSearch has not answered within
	 *                          {@code search.timeout}, and 500 for another failure of the search
	 */
	public Page<CustomerSearchHit> search(final String municipalityId, final CustomerSearch search, final List<String> namespaces, final Pageable pageable) {
		searchAvailability.verifyEnabled();
		final var text = search.getQuery().strip();
		if (WORD.matcher(text).results().count() > MAX_WORDS) {
			throw Problem.valueOf(BAD_REQUEST, TOO_MANY_WORDS);
		}
		if (pageable.getOffset() + pageable.getPageSize() > MAX_RESULT_WINDOW) {
			throw Problem.valueOf(BAD_REQUEST, BEYOND_RESULT_WINDOW);
		}

		final var partyType = search.getPartyType() == null ? null : PartyType.valueOf(search.getPartyType());
		final var query = new CustomerQuery(municipalityId, partyType, text, namespaces, isPhoneNumber(text), !WHITESPACE.matcher(text).find(), order(pageable.getSort()),
			searchProperties.timeout());
		final CustomerHits hits;
		try {
			hits = customerSearchIndex.search(query, (int) pageable.getOffset(), pageable.getPageSize());
		} catch (final SearchException e) {
			throw toProblem(e);
		}
		final var content = hits.customerIds().isEmpty() ? List.<CustomerSearchHit>of() : readOnlyTransaction.execute(_ -> toHits(municipalityId, hits.customerIds(), namespaces));
		return new PageImpl<>(content, pageable, hits.total());
	}

	/**
	 * @return true if the query looks like a phone number: only digits, white space, {@code +}, {@code -}, {@code (} and
	 *         {@code )}, with at least one digit
	 */
	private static boolean isPhoneNumber(final String text) {
		return PHONE_NUMBER.matcher(text).matches() && DIGIT.matcher(text).find();
	}

	/**
	 * @param  sort the requested order by {@code name}, ending with {@code id}
	 * @return      by name and id when the order has the name, and otherwise the best matches first, then by name and id
	 */
	static List<Order> order(final Sort sort) {
		if (sort.stream().noneMatch(order -> NAME.equals(order.getProperty()))) {
			return RELEVANCE_ORDER;
		}
		return sort.stream()
			.map(order -> new Order(NAME.equals(order.getProperty()) ? SortKey.NAME : SortKey.ID, order.getDirection()))
			.toList();
	}

	/**
	 * The failure as a problem, without OpenSearch's message, which can quote the query. A refused query, a timeout and an
	 * outage are logged on WARN, and another failure on ERROR, with the failure's types and codes only.
	 */
	private static ThrowableProblem toProblem(final SearchException failure) {
		final var description = SearchFailures.describe(failure);
		if (SearchFailures.isTimeout(failure)) {
			LOG.warn("A search was stopped, since OpenSearch did not answer in time: {}", description);
			return Problem.valueOf(GATEWAY_TIMEOUT, TIMED_OUT);
		}
		if (SearchFailures.isRefusedQuery(failure)) {
			LOG.warn("OpenSearch refused a search, which gives 400: {}", description);
			return Problem.valueOf(BAD_REQUEST, REFUSED_QUERY);
		}
		if (SearchFailures.isOutage(failure)) {
			LOG.warn("A search could not use OpenSearch, which gives 503: {}", description);
			return Problem.valueOf(SERVICE_UNAVAILABLE, UNAVAILABLE);
		}
		LOG.error("A search failed: {}", description);
		return Problem.valueOf(INTERNAL_SERVER_ERROR, FAILED);
	}

	/**
	 * Reads the hits from the database, in the order that OpenSearch gave them, with one query per table. A customer that
	 * is no longer in the database is left out.
	 */
	private List<CustomerSearchHit> toHits(final String municipalityId, final List<String> customerIds, final Collection<String> namespaces) {
		final var customers = customerRepository.findAllById(customerIds).stream()
			.collect(toMap(CustomerEntity::getId, Function.identity()));
		final var found = customerIds.stream()
			.map(customers::get)
			.filter(Objects::nonNull)
			.toList();
		if (found.isEmpty()) {
			return List.of();
		}
		final var foundIds = found.stream().map(CustomerEntity::getId).toList();
		final var persons = personsOf(found);
		final var addresses = customerAddressRepository.findByCustomerIdInOrderByAddressStreetAscIdAsc(foundIds).stream()
			.collect(groupingBy(address -> address.getCustomer().getId(), mapping(CustomerAddressEntity::getAddress, toList())));
		final var withProtectedContacts = contactReader.findCustomersWithProtectedContacts(municipalityId, foundIds, namespaces);
		return found.stream()
			.map(customer -> toCustomerSearchHit(customer,
				customer.getRegistryPartyId() == null ? null : persons.get(customer.getRegistryPartyId()),
				toAddresses(addresses.getOrDefault(customer.getId(), List.of())),
				withProtectedContacts.contains(customer.getId())))
			.toList();
	}

	/**
	 * @return the rows in {@code registry_person} of the persons that the customers point at, by partyId
	 */
	private Map<String, RegistryPersonEntity> personsOf(final List<CustomerEntity> customers) {
		final var registryPartyIds = customers.stream()
			.map(CustomerEntity::getRegistryPartyId)
			.filter(Objects::nonNull)
			.collect(toSet());
		if (registryPartyIds.isEmpty()) {
			return Map.of();
		}
		return registryPersonRepository.findByPartyIdIn(registryPartyIds).stream()
			.collect(toMap(RegistryPersonEntity::getPartyId, Function.identity()));
	}
}
