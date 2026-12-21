package se.sundsvall.partyoverview.service.search;

import java.net.ConnectException;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.hibernate.search.util.common.SearchException;
import org.hibernate.search.util.common.SearchTimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.domain.Sort.Order;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.api.model.Address;
import se.sundsvall.partyoverview.api.model.CustomerSearch;
import se.sundsvall.partyoverview.api.model.CustomerSearchHit;
import se.sundsvall.partyoverview.integration.db.CustomerAddressRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.AddressType;
import se.sundsvall.partyoverview.integration.db.model.CustomerAddressEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.PartyType;
import se.sundsvall.partyoverview.integration.db.model.RegistryPersonEntity;
import se.sundsvall.partyoverview.integration.db.search.CustomerQuery;
import se.sundsvall.partyoverview.integration.db.search.CustomerQuery.SortKey;
import se.sundsvall.partyoverview.integration.db.search.CustomerSearchIndex;
import se.sundsvall.partyoverview.integration.db.search.CustomerSearchIndex.CustomerHits;
import se.sundsvall.partyoverview.service.ContactReader;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.GATEWAY_TIMEOUT;
import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POSTAL_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.VISITING_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;

@ExtendWith({
	MockitoExtension.class, OutputCaptureExtension.class
})
class CustomerSearchServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final Duration TIMEOUT = Duration.ofSeconds(5);
	private static final PageRequest FIRST_PAGE = PageRequest.of(0, 20, Sort.by(Order.asc("id")));
	/** A word of the queries that must not be in a problem or in the log. */
	private static final String SECRET = "Hemlig";

	@Mock
	private CustomerSearchIndex customerSearchIndex;

	@Mock
	private CustomerRepository customerRepository;

	@Mock
	private CustomerAddressRepository customerAddressRepository;

	@Mock
	private RegistryPersonRepository registryPersonRepository;

	@Mock
	private ContactReader contactReader;

	@Mock
	private PlatformTransactionManager transactionManager;

	@Captor
	private ArgumentCaptor<CustomerQuery> queryCaptor;

	private CustomerSearchService service;

	@BeforeEach
	void setup() {
		service = service(true);
	}

	@Test
	void aSearchThatIsTurnedOffGives503() {
		final var turnedOff = service(false);

		assertThatThrownBy(() -> turnedOff.search(MUNICIPALITY_ID, search("Anna"), List.of(), FIRST_PAGE))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(SERVICE_UNAVAILABLE));
		verifyNoInteractions(customerSearchIndex, customerRepository);
	}

	@ParameterizedTest(name = "{0}")
	@CsvSource(delimiter = '|', value = {
		"Ett två tre fyra fem sex sju åtta nio tio| false",
		"070-123 45 67| false",
		"a.b-c/d e:f g h i j| false",
		"Ett två tre fyra fem sex sju åtta nio tio elva| true",
		"a.b-c/d e:f g h i j k| true"
	})
	void aQueryHasAtMostTenWords(final String query, final boolean refused) {
		if (refused) {
			assertThatThrownBy(() -> service.search(MUNICIPALITY_ID, search(query), List.of(), FIRST_PAGE))
				.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
					assertThat(problem.getStatus()).isEqualTo(BAD_REQUEST);
					assertThat(problem.getDetail()).isEqualTo(CustomerSearchService.TOO_MANY_WORDS);
				});
			verifyNoInteractions(customerSearchIndex);
		} else {
			when(customerSearchIndex.search(any(), anyInt(), anyInt())).thenReturn(new CustomerHits(List.of(), 0));

			assertThat(service.search(MUNICIPALITY_ID, search(query), List.of(), FIRST_PAGE)).isEmpty();
		}
	}

	@ParameterizedTest(name = "page {0} of {1}")
	@CsvSource({
		"99, 100, false",
		"0, 100, false",
		"499, 20, false",
		"100, 100, true",
		"500, 20, true",
		"10000, 1, true"
	})
	void aPageIsWithinTheFirst10000Hits(final int page, final int size, final boolean refused) {
		final var pageable = PageRequest.of(page, size, Sort.by(Order.asc("id")));

		if (refused) {
			assertThatThrownBy(() -> service.search(MUNICIPALITY_ID, search("Anna"), List.of(), pageable))
				.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
					assertThat(problem.getStatus()).isEqualTo(BAD_REQUEST);
					assertThat(problem.getDetail()).isEqualTo(CustomerSearchService.BEYOND_RESULT_WINDOW);
				});
			verifyNoInteractions(customerSearchIndex);
		} else {
			when(customerSearchIndex.search(any(), anyInt(), anyInt())).thenReturn(new CustomerHits(List.of(), 0));

			service.search(MUNICIPALITY_ID, search("Anna"), List.of(), pageable);

			verify(customerSearchIndex).search(any(), eq(page * size), eq(size));
		}
	}

	@ParameterizedTest(name = "\"{0}\"")
	@CsvSource(delimiter = '|', value = {
		"070-123 45 67| true| false",
		"0701234567| true| true",
		"+46 (0)70 123 45 67| true| false",
		"'  0701234567  '| true| true",
		"KC-23020004| false| true",
		"Anna 070-123 45 67| false| false",
		"Anna| false| true",
		"+ - ( )| false| false",
		"-()| false| true"
	})
	void thePhoneFieldsForAPhoneNumberAndTheReferenceFieldsWithoutWhiteSpace(final String query, final boolean phone, final boolean reference) {
		when(customerSearchIndex.search(queryCaptor.capture(), anyInt(), anyInt())).thenReturn(new CustomerHits(List.of(), 0));

		service.search(MUNICIPALITY_ID, search(query), List.of(), FIRST_PAGE);

		assertThat(queryCaptor.getValue().text()).isEqualTo(query.strip());
		assertThat(queryCaptor.getValue().phone()).isEqualTo(phone);
		assertThat(queryCaptor.getValue().reference()).isEqualTo(reference);
	}

	@Test
	void theQueryHasTheFiltersTheTimeoutAndThePage() {
		when(customerSearchIndex.search(queryCaptor.capture(), anyInt(), anyInt())).thenReturn(new CustomerHits(List.of(), 0));
		final var pageable = PageRequest.of(2, 25, Sort.by(Order.desc("name"), Order.desc("id")));

		service.search(MUNICIPALITY_ID, search("Anna").withPartyType("ENTERPRISE"), List.of("CONTACTCENTER", "BYGGR"), pageable);

		verify(customerSearchIndex).search(queryCaptor.getValue(), 50, 25);
		assertThat(queryCaptor.getValue()).isEqualTo(new CustomerQuery(MUNICIPALITY_ID, PartyType.ENTERPRISE, "Anna", List.of("CONTACTCENTER", "BYGGR"), false, true,
			List.of(new CustomerQuery.Order(SortKey.NAME, Direction.DESC), new CustomerQuery.Order(SortKey.ID, Direction.DESC)), TIMEOUT));
		verifyNoInteractions(customerRepository, contactReader);
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("orders")
	void theOrderIsByRelevanceUnlessTheNameIsAsked(final String description, final Sort sort, final List<CustomerQuery.Order> expected) {
		assertThat(CustomerSearchService.order(sort)).isEqualTo(expected);
	}

	private static Stream<Arguments> orders() {
		return Stream.of(
			arguments("by id only", Sort.by(Order.asc("id")), CustomerSearchService.RELEVANCE_ORDER),
			arguments("unsorted", Sort.unsorted(), CustomerSearchService.RELEVANCE_ORDER),
			arguments("by name", Sort.by(Order.asc("name"), Order.asc("id")),
				List.of(new CustomerQuery.Order(SortKey.NAME, Direction.ASC), new CustomerQuery.Order(SortKey.ID, Direction.ASC))),
			arguments("by name, descending", Sort.by(Order.desc("name"), Order.desc("id")),
				List.of(new CustomerQuery.Order(SortKey.NAME, Direction.DESC), new CustomerQuery.Order(SortKey.ID, Direction.DESC))));
	}

	@Test
	void theBestMatchesComeFirstThenByNameAndId() {
		assertThat(CustomerSearchService.RELEVANCE_ORDER).containsExactly(
			new CustomerQuery.Order(SortKey.RELEVANCE, Direction.DESC),
			new CustomerQuery.Order(SortKey.NAME, Direction.ASC),
			new CustomerQuery.Order(SortKey.ID, Direction.ASC));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("failures")
	void aFailureOfTheIndexIsAProblemWithoutItsMessage(final String description, final SearchException failure, final HttpStatus status, final String detail,
		final String logged, final CapturedOutput output) {
		when(customerSearchIndex.search(any(), anyInt(), anyInt())).thenThrow(failure);

		assertThatThrownBy(() -> service.search(MUNICIPALITY_ID, search(SECRET + " Andersson"), List.of(), FIRST_PAGE))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(status);
				assertThat(problem.getDetail()).isEqualTo(detail);
				assertThat(problem.getCause()).isNull();
			});
		assertThat(output.getAll()).contains(logged).doesNotContain(SECRET);
		verifyNoInteractions(customerRepository, contactReader);
	}

	private static Stream<Arguments> failures() {
		final var request = "Request: POST /customer-read/_search with parameters {} and 1 objects in payload: '{\"query\":\"%s Andersson\"}'\n".formatted(SECRET);
		return Stream.of(
			arguments("a timeout", new SearchTimeoutException("HSEARCH400590: Request execution exceeded the timeout of 5s. " + request), GATEWAY_TIMEOUT,
				CustomerSearchService.TIMED_OUT, "OpenSearch did not answer in time: SearchTimeoutException, HSEARCH400590"),
			arguments("too many clauses", new SearchException("HSEARCH400007: Elasticsearch request failed: " + SECRET + "\n" + request
				+ "Response: 500 'Internal Server Error' from 'localhost:9200' with body {\"error\":{\"root_cause\":[{\"type\":\"too_many_nested_clauses\"}],"
				+ "\"type\":\"search_phase_execution_exception\"},\"status\":500}"), BAD_REQUEST, CustomerSearchService.REFUSED_QUERY, "too_many_nested_clauses"),
			arguments("a query that OpenSearch refuses", new SearchException("HSEARCH400007: Elasticsearch request failed\n" + request
				+ "Response: 400 'Bad Request' from 'localhost:9200' with body {\"error\":{\"type\":\"illegal_argument_exception\",\"reason\":\"" + SECRET + "\"},\"status\":400}"),
				BAD_REQUEST, CustomerSearchService.REFUSED_QUERY, "status 400"),
			arguments("a server error", new SearchException("HSEARCH400007: Elasticsearch request failed\n" + request
				+ "Response: 503 'Service Unavailable' from 'localhost:9200' with body "), SERVICE_UNAVAILABLE, CustomerSearchService.UNAVAILABLE, "status 503"),
			arguments("too many requests", new SearchException("HSEARCH400007: Elasticsearch request failed\n" + request
				+ "Response: 429 'Too Many Requests' from 'localhost:9200' with body {\"error\":{\"type\":\"rejected_execution_exception\"},\"status\":429}"), SERVICE_UNAVAILABLE,
				CustomerSearchService.UNAVAILABLE, "status 429"),
			arguments("a cluster block", new SearchException("HSEARCH400007: Elasticsearch request failed\n" + request
				+ "Response: 403 'Forbidden' from 'localhost:9200' with body {\"error\":{\"type\":\"cluster_block_exception\"},\"status\":403}"), SERVICE_UNAVAILABLE,
				CustomerSearchService.UNAVAILABLE, "cluster_block_exception"),
			arguments("an OpenSearch that cannot be reached", new SearchException("HSEARCH400007: Elasticsearch request failed: Connection refused\n" + request,
				new ConnectException("Connection refused")), SERVICE_UNAVAILABLE, CustomerSearchService.UNAVAILABLE, "ConnectException"),
			arguments("another failure", new SearchException("HSEARCH000501: Unknown field '" + SECRET + "'"), INTERNAL_SERVER_ERROR, CustomerSearchService.FAILED,
				"A search failed: SearchException, HSEARCH000501"));
	}

	@Test
	void theHitsHaveTheDatabasesValuesInTheIndexsOrder() {
		final var anna = customer("c1", "Anna Andersson").withProtectionLevel(SECRECY_MARKING).withRegistryPartyId("p1");
		final var company = customer("c2", "Företaget AB").withPartyType(PartyType.ENTERPRISE);
		final var pageable = PageRequest.of(0, 3, Sort.by(Order.asc("id")));
		// c3 has been deleted since it was indexed
		when(customerSearchIndex.search(any(), anyInt(), anyInt())).thenReturn(new CustomerHits(List.of("c2", "c3", "c1"), 30));
		when(customerRepository.findAllById(List.of("c2", "c3", "c1"))).thenReturn(List.of(anna, company));
		when(registryPersonRepository.findByPartyIdIn(Set.of("p1"))).thenReturn(List.of(RegistryPersonEntity.create().withPartyId("p1").withClassified("J").withProtectedNr("N")));
		when(customerAddressRepository.findByCustomerIdInOrderByAddressStreetAscIdAsc(List.of("c2", "c1"))).thenReturn(List.of(
			address(anna, VISITING_ADDRESS, "Besöksgatan 2"),
			address(anna, POSTAL_ADDRESS, "Postgatan 1")));
		when(contactReader.findCustomersWithProtectedContacts(MUNICIPALITY_ID, List.of("c2", "c1"), List.of("BYGGR"))).thenReturn(Set.of("c2"));

		final var page = service.search(MUNICIPALITY_ID, search("Anna"), List.of("BYGGR"), pageable);

		assertThat(page.getTotalElements()).isEqualTo(30);
		assertThat(page.getContent()).containsExactly(
			CustomerSearchHit.create()
				.withPartyId("party-c2")
				.withPartyType("ENTERPRISE")
				.withProtectionLevel("NONE")
				.withName("Företaget AB")
				.withAddresses(List.of())
				.withHasProtectedContacts(true),
			CustomerSearchHit.create()
				.withPartyId("party-c1")
				.withPartyType("PRIVATE")
				.withProtectionLevel("SECRECY_MARKING")
				.withClassified("J")
				.withProtectedNr("N")
				.withName("Anna Andersson")
				.withAddresses(List.of(Address.create().withType("POSTAL_ADDRESS").withStreet("Postgatan 1"),
					Address.create().withType("VISITING_ADDRESS").withStreet("Besöksgatan 2")))
				.withHasProtectedContacts(false));
		verify(transactionManager).getTransaction(any());
		verify(transactionManager).commit(any());
	}

	@Test
	void customersWithoutAPersonReadNoPersons() {
		final var company = customer("c2", "Företaget AB").withPartyType(PartyType.ENTERPRISE);
		when(customerSearchIndex.search(any(), anyInt(), anyInt())).thenReturn(new CustomerHits(List.of("c2"), 1));
		when(customerRepository.findAllById(List.of("c2"))).thenReturn(List.of(company));
		when(contactReader.findCustomersWithProtectedContacts(MUNICIPALITY_ID, List.of("c2"), List.of())).thenReturn(Set.of());

		final var page = service.search(MUNICIPALITY_ID, search("Företaget"), List.of(), FIRST_PAGE);

		assertThat(page.getContent()).extracting(CustomerSearchHit::getPartyId).containsExactly("party-c2");
		verifyNoInteractions(registryPersonRepository);
	}

	@Test
	void noHitsReadNothingFromTheDatabase() {
		when(customerSearchIndex.search(any(), anyInt(), anyInt())).thenReturn(new CustomerHits(List.of(), 0));

		final var page = service.search(MUNICIPALITY_ID, search("Anna"), List.of(), FIRST_PAGE);

		assertThat(page.getContent()).isEmpty();
		assertThat(page.getTotalElements()).isZero();
		verifyNoInteractions(customerRepository, customerAddressRepository, registryPersonRepository, contactReader, transactionManager);
	}

	@Test
	void hitsThatAreAllDeletedReadNoMore() {
		when(customerSearchIndex.search(any(), anyInt(), anyInt())).thenReturn(new CustomerHits(List.of("c9"), 1));
		when(customerRepository.findAllById(List.of("c9"))).thenReturn(List.of());

		final var page = service.search(MUNICIPALITY_ID, search("Anna"), List.of(), FIRST_PAGE);

		assertThat(page.getContent()).isEmpty();
		verify(customerRepository).findAllById(List.of("c9"));
		verifyNoMoreInteractions(customerRepository);
		verifyNoInteractions(customerAddressRepository, registryPersonRepository, contactReader);
	}

	private CustomerSearchService service(final boolean enabled) {
		return new CustomerSearchService(new SearchAvailability(enabled), new SearchProperties(TIMEOUT, null, null), customerSearchIndex, customerRepository,
			customerAddressRepository, registryPersonRepository, contactReader, transactionManager);
	}

	private static CustomerSearch search(final String query) {
		return CustomerSearch.create().withQuery(query);
	}

	private static CustomerEntity customer(final String id, final String name) {
		return CustomerEntity.create()
			.withId(id)
			.withMunicipalityId(MUNICIPALITY_ID)
			.withPartyId("party-" + id)
			.withPartyType(PartyType.PRIVATE)
			.withName(name)
			.withProtectionLevel(NONE);
	}

	private static CustomerAddressEntity address(final CustomerEntity customer, final AddressType type, final String street) {
		return CustomerAddressEntity.create()
			.withCustomer(customer)
			.withAddress(AddressEmbeddable.create().withAddressType(type).withStreet(street));
	}
}
