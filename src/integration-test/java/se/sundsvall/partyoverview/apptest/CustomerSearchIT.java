package se.sundsvall.partyoverview.apptest;

import generated.se.sundsvall.partyoverview.Activity;
import generated.se.sundsvall.partyoverview.Address;
import generated.se.sundsvall.partyoverview.AddressType;
import generated.se.sundsvall.partyoverview.ObjectDetails;
import generated.se.sundsvall.partyoverview.ObjectMessage;
import generated.se.sundsvall.partyoverview.ObjectType;
import generated.se.sundsvall.partyoverview.Operation;
import generated.se.sundsvall.partyoverview.Party;
import generated.se.sundsvall.partyoverview.PartyType;
import jakarta.persistence.EntityManagerFactory;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.hibernate.search.mapper.orm.Search;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import se.sundsvall.dept44.test.AbstractAppTest;
import se.sundsvall.dept44.test.annotation.wiremock.WireMockAppTestSuite;
import se.sundsvall.partyoverview.Application;
import se.sundsvall.partyoverview.api.model.ReindexJob;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.service.message.MessageService;
import se.sundsvall.partyoverview.service.search.SearchIndexWriter;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.boot.logging.LogLevel.TRACE;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpStatus.ACCEPTED;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.test.context.jdbc.SqlMergeMode.MergeMode.MERGE;

/**
 * The customer search against OpenSearch 3.6 in a container (§6.2). Before each test the index is created anew and
 * every customer in the database is written to it, so a change in the database after that leaves the document stale.
 */
@WireMockAppTestSuite(files = "classpath:/CustomerSearchIT/", classes = Application.class)
@TestPropertySource(properties = {
	"spring.jpa.properties.hibernate.search.enabled=true",
	"dept44.rabbitmq.enabled=false"
})
@ExtendWith(OutputCaptureExtension.class)
@SqlMergeMode(MERGE)
@Sql({
	"/db/scripts/truncate.sql",
	"/db/scripts/testdata-customer-search.sql"
})
class CustomerSearchIT extends AbstractAppTest {

	private static final String PATH = "/2281/customers/search";
	private static final String ANNA = "9a130000-0000-4000-8000-000000000001";
	private static final String BERTIL = "9a130000-0000-4000-8000-000000000002";
	private static final String SCA = "9a130000-0000-4000-8000-000000000003";
	private static final String OVERIFIERADE_BOLAGET = "9a130000-0000-4000-8000-000000000004";
	private static final String PETRA = "9a130000-0000-4000-8000-000000000006";
	private static final String KALLE = "9a130000-0000-4000-8000-000000000007";
	private static final String KONTORSBOLAGET = "9a130000-0000-4000-8000-000000000008";
	private static final String LIKA_NAMN_FIRST = "9a130000-0000-4000-8000-000000000009";
	private static final String LIKA_NAMN_SECOND = "9a130000-0000-4000-8000-000000000010";
	private static final String ANNA_ANNAN = "9a130000-0000-4000-8000-000000000011";
	private static final String NILS = "9a130000-0000-4000-8000-000000000014";
	private static final String MANGA_NAMNRYMDER = "9a130000-0000-4000-8000-000000000020";
	/** Ten words that are all in the customer of testdata-customer-search-90-namespaces.sql. */
	private static final String TEN_WORDS = "Många Namnrymder Ånggatan Sundsvall Kontakta Personsson Fiskevatten Båtplats Bryggan lagas";
	private static final String PAYLOAD_LOGGER = "se.sundsvall.dept44.payload";
	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private CustomerRepository customerRepository;

	@Autowired
	private SearchIndexWriter searchIndexWriter;

	@Autowired
	private MessageService messageService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private LoggingSystem loggingSystem;

	@BeforeEach
	void indexEveryCustomer() {
		// Logbook writes the calls to the payload logger at TRACE, and a context that turned it off can be reused
		loggingSystem.setLogLevel(PAYLOAD_LOGGER, TRACE);
		Search.mapping(entityManagerFactory).scope(Object.class).schemaManager().dropAndCreate();
		searchIndexWriter.write(customerRepository.findAll().stream().map(CustomerEntity::getId).toList());
		refreshIndex();
	}

	@Test
	void test01_aHitHasTheCustomersValues() {
		setupCall()
			.withServicePath(PATH)
			.withHttpMethod(POST)
			.withRequest(request("Petra Skyddad"))
			.withExpectedResponseStatus(OK)
			.withExpectedResponse("response.json")
			.sendRequestAndVerifyResponse();
	}

	@Test
	void test02_findsTheNameAndEachAddress() {
		assertThat(hits("Anna Andersson")).containsExactly(ANNA);
		assertThat(hits("Storgatan 1")).containsExactly(ANNA);
		assertThat(hits("Fjällvägen")).containsExactly(ANNA);
		assertThat(hits("Östersund")).containsExactly(ANNA);
		assertThat(hits("83131")).containsExactly(ANNA);
	}

	@Test
	void test03_findsContactDetailsAndContactPersons() {
		assertThat(hits("anna@example.com")).containsExactly(ANNA);
		// A contact person in a private customer's errand, with the contact person's address
		assertThat(hits("Gustav Granne")).containsExactly(ANNA);
		assertThat(hits("Grannvägen 5")).containsExactly(ANNA);
		assertThat(hits("Sigrid Skyddad")).containsExactly(SCA);
		assertThat(hits("Ulla Overifierad")).containsExactly(OVERIFIERADE_BOLAGET);
	}

	@Test
	void test04_findsEngagementsAndNotes() {
		assertThat(hits("Felparkerad bil")).containsExactly(ANNA);
		assertThat(hits("PARKERING")).containsExactly(ANNA);
		assertThat(hits("KC-23020004")).containsExactly(ANNA);
		assertThat(hits("PRH-2022-000001")).containsExactlyInAnyOrder(PETRA, KALLE);
		// A reference with a space, which the whole query must be
		assertThat(hits("bygg 2026-000123")).containsExactly(SCA);
		assertThat(hits("?namespace=BYGGR", "BYGG 2026-000123")).containsExactly(SCA);
		assertThat(hits("SCA BYGG 2026-000123")).isEmpty();
		assertThat(hits("zzz")).containsExactly(BERTIL);
	}

	@Test
	void test05_findsACompanysBusinessAndWorkplaces() {
		// The SNI name and the business description
		assertThat(hits("skogsbruk")).containsExactly(SCA);
		assertThat(hits("trävaror")).containsExactly(SCA);
		// The workplace's name and address
		assertThat(hits("Bollsta sågverk")).containsExactly(SCA);
		assertThat(hits("Bollstabruk")).containsExactly(SCA);
	}

	@Test
	void test06_aNamespaceFilterSearchesItsNamespacesAndTheGlobalFields() {
		assertThat(hits("?namespace=CONTACTCENTER", "Felparkerad")).containsExactly(ANNA);
		assertThat(hits("?namespace=BYGGR", "Felparkerad")).isEmpty();
		assertThat(hits("?namespace=CONTACTCENTER", "KC-23020004")).containsExactly(ANNA);
		assertThat(hits("?namespace=BYGGR", "KC-23020004")).isEmpty();
		assertThat(hits("?namespace=CONTACTCENTER", "Sigrid")).isEmpty();
		assertThat(hits("?namespace=CONTACTCENTER&namespace=BYGGR", "Sigrid")).containsExactly(SCA);
		// A note without a namespace, and one in BYGGR
		assertThat(hits("?namespace=BYGGR", "zzz")).containsExactly(BERTIL);
		assertThat(hits("?namespace=BYGGR", "virkesstapeln")).containsExactly(SCA);
		assertThat(hits("?namespace=CONTACTCENTER", "virkesstapeln")).isEmpty();
	}

	@Test
	void test07_findsAProtectedCustomerLikeAnyOther() {
		assertThat(hits("PRH-2022-000001")).contains(PETRA);
		assertThat(hits("Petra Skyddad")).containsExactly(PETRA);
		assertThat(hits("Hemliga gatan 7")).containsExactly(PETRA);
		assertThat(hits("petra@example.com")).containsExactly(PETRA);
		assertThat(hits("060-55 55 55")).containsExactly(PETRA);
		assertThat(hits("?namespace=CONTACTCENTER", "Ansökan om färdtjänst")).containsExactlyInAnyOrder(PETRA, KALLE);
		assertThat(hits("ringde")).containsExactly(PETRA);
	}

	@Test
	void test08_aHitHasTheDatabasesValuesAlsoWhenTheDocumentIsStale() {
		jdbcTemplate.update("update customer set name = 'Petra Nyttnamn', protection_level = 'PROTECTED_REGISTRATION' where party_id = ?", PETRA);
		jdbcTemplate.update("update registry_person set protection = 'PROTECTED_REGISTRATION', classified = null, protected_nr = 'J' where party_id = ?", PETRA);
		jdbcTemplate.update("delete from customer where party_id = ?", KALLE);

		final var page = search("", request("PRH-2022-000001"));

		assertThat(partyIds(page)).containsExactly(PETRA);
		final var petra = page.path("content").path(0);
		assertThat(petra.path("name").asString()).isEqualTo("Petra Nyttnamn");
		assertThat(petra.path("protectionLevel").asString()).isEqualTo("PROTECTED_REGISTRATION");
		assertThat(petra.path("protectedNr").asString()).isEqualTo("J");
		assertThat(petra.path("classified").isString()).isFalse();
	}

	@Test
	void test09_hasProtectedContactsCountsTheContactPersonsInTheFilter() {
		final var sigrid = search("", request("Sigrid Skyddad")).path("content").path(0);
		assertThat(sigrid.path("protectionLevel").asString()).isEqualTo("NONE");
		assertThat(sigrid.path("hasProtectedContacts").asBoolean()).isTrue();
		// UNKNOWN counts, UNVERIFIED does not
		assertThat(hasProtectedContacts("", "Okända")).isTrue();
		assertThat(hasProtectedContacts("", "Overifierade")).isFalse();
		// Sigrid is a contact person in BYGGR
		assertThat(hasProtectedContacts("?namespace=CONTACTCENTER", "SCA")).isFalse();
		assertThat(hasProtectedContacts("?namespace=BYGGR", "SCA")).isTrue();
	}

	@Test
	void test10_hasProtectedContactsShowsANewLevelWithoutReindexing() {
		assertThat(hasProtectedContacts("", "SCA")).isTrue();

		jdbcTemplate.update("update registry_person set protection = 'NONE', protected_nr = null where party_id = '9a130000-0000-4000-8000-000000000012'");

		assertThat(hasProtectedContacts("", "SCA")).isFalse();
	}

	@Test
	void test11_findsAPhoneNumberInAnyFormat() {
		// Only in a contact person in CONTACTCENTER, and found without a filter
		assertThat(hits("060 12 34 56")).containsExactly(ANNA);
		assertThat(hits("+46 (0)60-12 34 56")).containsExactly(ANNA);
		assertThat(hits("?namespace=BYGGR", "060123456")).isEmpty();
		assertThat(hits("+46 70 123 45 67")).containsExactlyInAnyOrder(ANNA, BERTIL);
		assertThat(hits("?namespace=BYGGR", "0701234567")).containsExactly(BERTIL);
		// With a letter the phone fields are not searched, so every word must be in the text
		assertThat(hits("Anna 070-123 45 67")).containsExactly(ANNA);
		// With a filter
		assertThat(hits("?namespace=CONTACTCENTER", "060 12 34 56")).containsExactly(ANNA);
		assertThat(hits("?namespace=CONTACTCENTER", "Anna 070-123 45 67")).containsExactly(ANNA);
		// Pasted with no-break spaces
		assertThat(hits("060\u00A012\u00A034\u00A056")).containsExactly(ANNA);
	}

	@Test
	void test12_theQueryHasOnlyTheSyntaxOfDecision25b() {
		assertThat(hits("-zzz")).containsExactly(BERTIL);
		assertThat(hits("Bertil | Petra")).containsExactlyInAnyOrder(BERTIL, PETRA);
		assertThat(hits("\"Anna Andersson\"")).containsExactly(ANNA);
		assertThat(search("", request("*")).path("page").path("totalElements").asInt()).isZero();
		assertThat(search("", request("~")).path("page").path("totalElements").asInt()).isZero();
		assertThat(search("", request("\u00A0")).path("page").path("totalElements").asInt()).isZero();
		// With a filter
		assertThat(hits("?namespace=CONTACTCENTER", "-zzz")).containsExactly(BERTIL);
		assertThat(hits("?namespace=CONTACTCENTER", "Bertil | Petra")).containsExactlyInAnyOrder(BERTIL, PETRA);
		assertThat(search("?namespace=CONTACTCENTER", request("*")).path("page").path("totalElements").asInt()).isZero();
		assertThat(search("?namespace=CONTACTCENTER", request("~")).path("page").path("totalElements").asInt()).isZero();
		assertThat(search("?namespace=CONTACTCENTER", request("\u00A0")).path("page").path("totalElements").asInt()).isZero();
	}

	@Test
	void test13_everyWordMustBeInSomeField() {
		// Anna Assistent is a contact person in CONTACTCENTER, and Kontorsbolaget's address is in Sundsvall
		assertThat(hits("Anna Sundsvall")).containsExactlyInAnyOrder(ANNA, KONTORSBOLAGET);
		assertThat(hits("?namespace=CONTACTCENTER", "Anna Sundsvall")).containsExactlyInAnyOrder(ANNA, KONTORSBOLAGET);
		assertThat(hits("?namespace=BYGGR", "Anna Sundsvall")).containsExactly(ANNA);
		assertThat(hits("Anna Bollstabruk")).isEmpty();
	}

	@Test
	void test14_onlyCustomersOfTheMunicipalityAndKindThatMatchTheQuery() {
		assertThat(hits("Anna")).containsExactlyInAnyOrder(ANNA, KONTORSBOLAGET);
		assertThat(partyIds(search("", request("Anna", "ENTERPRISE")))).containsExactly(KONTORSBOLAGET);
		assertThat(partyIds(search("", request("Anna", "PRIVATE")))).containsExactly(ANNA);
		assertThat(partyIds(search("/2262/customers/search", "", request("Anna")))).containsExactly(ANNA_ANNAN);
	}

	@Test
	void test15_hitsThatSortEquallyComeInTheOrderOfTheirIds() {
		assertThat(hits("Lika Namn")).containsExactly(LIKA_NAMN_FIRST, LIKA_NAMN_SECOND);
		assertThat(hits("?sort=name", "Lika Namn")).containsExactly(LIKA_NAMN_FIRST, LIKA_NAMN_SECOND);
		assertThat(hits("?sort=name,desc", "Lika Namn")).containsExactly(LIKA_NAMN_SECOND, LIKA_NAMN_FIRST);
		assertThat(hits("?sort=name", "Sundsvall")).startsWith(ANNA, BERTIL);
	}

	@Test
	void test16_aPageIsAtMost100HitsWithin10000() {
		assertThat(search("?size=500", request("Sundsvall")).path("page").path("size").asInt()).isEqualTo(100);
		assertThat(search("?page=99&size=100", request("Sundsvall")).path("content").isEmpty()).isTrue();

		final var beyond = searchFails("?page=100&size=100", request("Sundsvall"), BAD_REQUEST);

		assertThat(beyond.path("detail").asString()).contains("10000");
	}

	@Test
	void test17_refusesAQueryOrFilterThatIsTooLarge() {
		assertThat(searchFails("", request(TEN_WORDS + " elva"), BAD_REQUEST).path("detail").asString()).contains("10 words");
		final var elevenNamespaces = String.join("&", IntStream.rangeClosed(1, 11).mapToObj(n -> "namespace=NS" + n).toList());
		assertThat(searchFails("?" + elevenNamespaces, request("Anna"), BAD_REQUEST).path("status").asInt()).isEqualTo(400);
		assertThat(searchFails("?sort=partyType", request("Anna"), BAD_REQUEST).path("detail").asString()).isEqualTo("The list can only be sorted by name");
		assertThat(searchFails("", request("a".repeat(256)), BAD_REQUEST).path("status").asInt()).isEqualTo(400);
		assertThat(searchFails("", request(" "), BAD_REQUEST).path("status").asInt()).isEqualTo(400);
	}

	@Test
	@Sql("/db/scripts/testdata-customer-search-90-namespaces.sql")
	void test18_theLargestQueryWithoutAFilterAgainst90Namespaces() {
		assertThat(hits(TEN_WORDS)).containsExactly(MANGA_NAMNRYMDER);
	}

	@Test
	@Sql({
		"/db/scripts/testdata-customer-search-90-namespaces.sql",
		"/db/scripts/testdata-customer-search-60-more-namespaces.sql"
	})
	void test19_aQueryWithTooManyClausesGives400WithoutOpenSearchsMessage(final CapturedOutput output) {
		final var problem = searchFails("", request(TEN_WORDS), BAD_REQUEST);

		assertThat(problem.path("detail").asString()).isEqualTo("The search index cannot run the query. Search with fewer words or namespaces");
		assertThat(problem.toString()).doesNotContain("Personsson", "clause");
		assertThat(output.getAll()).contains("OpenSearch refused a search").doesNotContain("Personsson");
		// With a filter the query has fewer clauses
		assertThat(hits("?namespace=NS150", TEN_WORDS)).containsExactly(MANGA_NAMNRYMDER);
	}

	@Test
	void test20_theQueryIsNeitherInTheUrlNorInTheLog(final CapturedOutput output) {
		assertThat(hits("Hemlighetsmakeri")).isEmpty();
		assertThat(hits("Petra Skyddad")).containsExactly(PETRA);

		assertThat(output.getAll()).contains(PATH).doesNotContain("Hemlighetsmakeri", "Skyddad");
	}

	@Test
	void test21_aMessageInANewNamespaceBecomesSearchableThroughTheRelay() {
		assertThat(hits("Fiskevårdsavgift")).isEmpty();

		messageService.handle("SUPPORT_MANAGEMENT", UUID.randomUUID().toString(), errandOfNils());

		await().pollInSameThread().atMost(30, SECONDS).untilAsserted(() -> assertThat(hits("Fiskevårdsavgift")).containsExactly(NILS));
		assertThat(hits("?namespace=FISKE", "Nils Fiskevårdsavgift")).containsExactly(NILS);
		assertThat(hits("?namespace=CONTACTCENTER", "Fiskevårdsavgift")).isEmpty();
	}

	@Test
	void test22_aReindexingMakesEveryCustomerSearchable() {
		Search.mapping(entityManagerFactory).scope(Object.class).schemaManager().dropAndCreate();
		assertThat(hits("Anna")).isEmpty();

		final var headers = new HttpHeaders();
		headers.add("X-Sent-By", "joe01doe; type=adAccount");
		final var started = restTemplate.exchange("/search/reindex-jobs", POST, new HttpEntity<>(headers), ReindexJob.class);
		assertThat(started.getStatusCode()).isEqualTo(ACCEPTED);
		final var status = await().atMost(120, SECONDS)
			.until(() -> restTemplate.getForEntity("/search/reindex-jobs/" + started.getBody().getId(), ReindexJob.class).getBody().getStatus(), job -> !"RUNNING".equals(job));
		assertThat(status).isEqualTo("COMPLETED");

		assertThat(hits("Anna")).containsExactlyInAnyOrder(ANNA, KONTORSBOLAGET);
	}

	private List<String> hits(final String query) {
		return hits("", query);
	}

	private List<String> hits(final String parameters, final String query) {
		return partyIds(search(parameters, request(query)));
	}

	private boolean hasProtectedContacts(final String parameters, final String query) {
		final var hits = search(parameters, request(query)).path("content");
		assertThat(hits.size()).isOne();
		return hits.path(0).path("hasProtectedContacts").asBoolean();
	}

	private JsonNode search(final String parameters, final String request) {
		return search(PATH, parameters, request);
	}

	private JsonNode search(final String path, final String parameters, final String request) {
		return setupCall()
			.withServicePath(path + parameters)
			.withHttpMethod(POST)
			.withRequest(request)
			.withExpectedResponseStatus(OK)
			.sendRequestAndVerifyResponse()
			.andReturnBody(new TypeReference<JsonNode>() {});
	}

	private JsonNode searchFails(final String parameters, final String request, final HttpStatus status) {
		return setupCall()
			.withServicePath(PATH + parameters)
			.withHttpMethod(POST)
			.withRequest(request)
			.withExpectedResponseStatus(status)
			.sendRequestAndVerifyResponse()
			.andReturnBody(new TypeReference<JsonNode>() {});
	}

	private void refreshIndex() {
		Search.mapping(entityManagerFactory).scope(CustomerEntity.class).workspace().refresh();
	}

	private static List<String> partyIds(final JsonNode page) {
		final var partyIds = new ArrayList<String>();
		page.path("content").forEach(hit -> partyIds.add(hit.path("partyId").asString()));
		return partyIds;
	}

	private static String request(final String query) {
		return request(query, null);
	}

	private static String request(final String query, final String partyType) {
		final var body = new HashMap<String, String>();
		body.put("query", query);
		body.put("partyType", partyType);
		return MAPPER.writeValueAsString(body);
	}

	/**
	 * An errand in the namespace FISKE, which the index has no field for, of Nils, who becomes a customer. Nils has a row
	 * in
	 * {@code registry_person}, so that Citizen is not called.
	 */
	private static ObjectMessage errandOfNils() {
		final var modified = OffsetDateTime.parse("2026-12-20T10:00:00Z");
		return new ObjectMessage()
			.withOperation(Operation.UPDATE)
			.withObjectType(ObjectType.ERRAND)
			.withMunicipalityId("2281")
			.withNamespace("FISKE")
			.withObjectId("errand-fiske-1")
			.withVersion(1L)
			.withSourceModified(modified)
			.withActivities(new ArrayList<>(List.of(new Activity().withType("CREATED").withOccurredAt(modified))))
			.withObject(new ObjectDetails()
				.withReference("FISKE-2026-1")
				.withTitle("Fiskevårdsavgift")
				.withStatus("ONGOING"))
			.withParties(new ArrayList<>(List.of(new Party()
				.withPartyId(UUID.fromString(NILS))
				.withPartyType(PartyType.PRIVATE)
				.withRoles(new ArrayList<>(List.of("APPLICANT")))
				.withName("Nils Nykomling")
				.withAddresses(new ArrayList<>(List.of(new Address()
					.withType(AddressType.POSTAL_ADDRESS)
					.withStreet("Nygatan 1")
					.withPostalCode("85243")
					.withCity("Sundsvall")))))));
	}
}
