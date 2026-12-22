package se.sundsvall.partyoverview.apptest;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import org.apache.http.entity.ContentType;
import org.apache.http.nio.entity.NStringEntity;
import org.elasticsearch.client.Request;
import org.elasticsearch.client.ResponseException;
import org.hibernate.search.mapper.orm.Search;
import org.hibernate.search.util.common.SearchException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.partyoverview.Application;
import se.sundsvall.partyoverview.api.model.ReindexJob;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.search.OpenSearchClient;
import se.sundsvall.partyoverview.service.search.SearchIndexMarker;
import se.sundsvall.partyoverview.service.search.SearchIndexRelay;
import se.sundsvall.partyoverview.service.search.SearchIndexWriter;
import se.sundsvall.partyoverview.service.search.SearchSchemaInitializer;
import se.sundsvall.partyoverview.service.search.exception.SearchIndexRejectedException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static java.util.concurrent.TimeUnit.SECONDS;
import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.awaitility.Awaitility.await;
import static org.hibernate.search.mapper.pojo.work.IndexingPlanSynchronizationStrategy.writeSync;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpStatus.ACCEPTED;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.OK;

/**
 * The search index against OpenSearch 3.6 in a container, with the search turned on (§6.2): the documents and the index
 * are read from OpenSearch directly. The search endpoint is shown in CustomerSearchIT.
 */
@ActiveProfiles("it")
@SpringBootTest(
	webEnvironment = WebEnvironment.RANDOM_PORT,
	classes = Application.class,
	properties = {
		"spring.jpa.properties.hibernate.search.enabled=true",
		"dept44.rabbitmq.enabled=false"
	})
@AutoConfigureTestRestTemplate
@Sql({
	"/db/scripts/truncate.sql",
	"/db/scripts/testdata-search.sql"
})
class SearchIndexIT {

	private static final String COMPANY = "c5000000-0000-4000-8000-000000000001";
	private static final String PRIVATE = "c5000000-0000-4000-8000-000000000002";
	private static final String UNKNOWN_PROTECTION = "c5000000-0000-4000-8000-000000000003";
	private static final String WITHOUT_PROFILE = "c5000000-0000-4000-8000-000000000004";
	private static final String MISSING = "c5000000-0000-4000-8000-000000000099";
	private static final String SENT_BY = "joe01doe; type=adAccount";
	private static final String JOBS = "/search/reindex-jobs";
	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private OpenSearchClient openSearchClient;

	@Autowired
	private SearchIndexMarker searchIndexMarker;

	@Autowired
	private SearchIndexWriter searchIndexWriter;

	@Autowired
	private LockProvider lockProvider;

	@Autowired
	private SearchSchemaInitializer searchSchemaInitializer;

	@Autowired
	private TestRestTemplate restTemplate;

	@BeforeEach
	void emptyIndex() {
		// The container starts without the index, which SearchSchemaInitializer leaves to the reindexing
		Search.mapping(entityManagerFactory).scope(Object.class).schemaManager().dropAndCreate();
	}

	@Test
	void theStartLeavesAMissingIndexToTheReindexing() throws IOException {
		Search.mapping(entityManagerFactory).scope(Object.class).schemaManager().dropIfExisting();

		searchSchemaInitializer.onApplicationReady();

		// An index created empty would make the health UP while every document is missing
		await().during(3, SECONDS).atMost(10, SECONDS).until(() -> !openSearchClient.indexExists());
		assertThat(openSearchHealth().path("status").asString()).isEqualTo("RESTRICTED");
		assertThat(openSearchHealth().path("details").path("index").isString()).isTrue();
	}

	@Test
	void aStuckRelayAndAReindexingThatCannotDropTheIndexAreRestricted() throws IOException {
		readOnlyCluster(true);
		try {
			mark(COMPANY);
			jdbcTemplate.update("update search_index_queue set created = now() - interval 1 day where customer_id = ?", COMPANY);

			await().atMost(30, SECONDS).until(() -> openSearchHealth().path("details").path("relay").isString());
			assertThat(openSearchHealth().path("status").asString()).isEqualTo("RESTRICTED");

			final var job = restTemplate.exchange(JOBS, POST, new HttpEntity<>(sentBy()), ReindexJob.class).getBody();

			assertThat(awaitJob(job.getId()).getStatus()).isEqualTo("FAILED");
			assertThat(attempts()).isEqualTo(Map.of(COMPANY, 0));
			final var health = openSearchHealth();
			assertThat(health.path("status").asString()).isEqualTo("RESTRICTED");
			assertThat(health.path("details").path("reindexing").isString()).isTrue();
		} finally {
			readOnlyCluster(false);
		}
	}

	@Test
	void spikeWriteSyncThrowsWhenOpenSearchRejectsADocument() throws IOException {
		breakNamespace("contactcenter");

		// Hibernate Search's own API, as SearchIndexWriter uses it
		assertThatExceptionOfType(SearchException.class).isThrownBy(() -> transactionTemplate.executeWithoutResult(_ -> {
			final var session = Search.session(entityManager);
			session.indexingPlanSynchronizationStrategy(writeSync());
			session.indexingPlan().addOrUpdate(entityManager.find(CustomerEntity.class, COMPANY));
			session.indexingPlan().execute();
		})).withMessageContaining("HSEARCH400008");

		assertThatExceptionOfType(SearchIndexRejectedException.class)
			.isThrownBy(() -> searchIndexWriter.write(List.of(COMPANY)))
			.withMessageContaining("status 400")
			.withMessageNotContaining("Kalle");
		assertThat(document(COMPANY)).isNull();
	}

	@Test
	void theRelayIndexesTheMarkedCustomersRightAfterTheCommit() throws IOException {
		mark(COMPANY, PRIVATE, UNKNOWN_PROTECTION, WITHOUT_PROFILE);

		awaitEmptyQueue();
		final var company = document(COMPANY);
		assertThatJson(company.toString()).whenIgnoringPaths("_entity_type").isEqualTo("""
			{
			  "id": "%s",
			  "municipalityId": "2281",
			  "partyType": "ENTERPRISE",
			  "name": "Skogsbolaget AB",
			  "name_sort": "Skogsbolaget AB",
			  "protectionLevel": "NONE",
			  "careOf": "Ekonomiavdelningen",
			  "street": "Skogsvägen 1",
			  "postalCode": "85230",
			  "city": "Sundsvall",
			  "business": ["Skogsförvaltning", "Skogsbruk och sågverk"],
			  "workplaces": ["Sågverket i Skog", "Sågvägen 3 85234 Sundsvall"],
			  "contacts_ns_contactcenter": ["info@skogsbolaget.example", "+46 70-123 45 67", "Kalle Kontakt", "Kontaktgatan 4 85233 Sundsvall", "0046701234568"],
			  "phones_ns_contactcenter": ["0701234567", "0701234568"],
			  "phones_global": ["060123456", "060654321"],
			  "engagements_ns_contactcenter": ["Bygglov för garage", "BYGGLOV"],
			  "references_ns_contactcenter": ["KC-23020004", "errand-51"]
			}""".formatted(COMPANY));

		// A protected customer has the same fields, and a value without digits is no phone number
		final var unknownProtection = document(UNKNOWN_PROTECTION);
		assertThat(unknownProtection.path("protectionLevel").asString()).isEqualTo("UNKNOWN");
		assertThat(unknownProtection.has("contacts_global")).isTrue();
		assertThat(unknownProtection.has("phones_global")).isFalse();

		final var privateCustomer = document(PRIVATE);
		assertThat(privateCustomer.path("notes_global")).hasToString("[\"Samtal\",\"Bertil ringde om arrendet.\"]");
		assertThat(privateCustomer.path("notes_ns_contactcenter")).hasToString("[\"Besök\",\"Bertil besökte kontaktcenter.\"]");
		assertThat(privateCustomer.path("engagements_global")).hasToString("[\"Arrende av mark\",\"ARRENDE\"]");
		assertThat(privateCustomer.path("references_global")).hasToString("\"contract-52\"");
		assertThat(privateCustomer.has("business")).isFalse();
		assertThat(document(WITHOUT_PROFILE).has("business")).isFalse();
	}

	@Test
	void theRelayRemovesACustomerThatIsMissing() throws IOException {
		mark(COMPANY);
		awaitEmptyQueue();
		assertThat(document(COMPANY)).isNotNull();

		jdbcTemplate.update("delete from customer where id = ?", COMPANY);
		mark(COMPANY, MISSING);

		awaitEmptyQueue();
		assertThat(document(COMPANY)).isNull();
	}

	/**
	 * Hibernate Search's listeners are turned off, so a change through JPA reaches the index only with a mark.
	 */
	@Test
	void aChangeWithoutAMarkIsNotIndexed() throws IOException {
		mark(COMPANY);
		awaitEmptyQueue();

		transactionTemplate.executeWithoutResult(_ -> entityManager.find(CustomerEntity.class, COMPANY).setName("Nya Skogsbolaget AB"));

		assertThat(document(COMPANY).path("name").asString()).isEqualTo("Skogsbolaget AB");
	}

	@Test
	void theRelayCountsAnAttemptOnlyOnARowThatFailsOnItsOwn() throws IOException {
		breakNamespace("contactcenter");
		// A namespace that cannot be part of a field name, so that the document cannot be built
		jdbcTemplate.update("update note set namespace = 'a.b' where id = '5e500000-0000-4000-8000-000000000002'");

		mark(COMPANY, PRIVATE, UNKNOWN_PROTECTION);

		await().atMost(30, SECONDS).until(() -> attempts().equals(Map.of(COMPANY, 1, PRIVATE, 1)));
		assertThat(document(UNKNOWN_PROTECTION)).isNotNull();
		assertThat(document(COMPANY)).isNull();
		assertThat(document(PRIVATE)).isNull();
	}

	@Test
	void theNormalizersSortNamesAndPhoneNumbers() throws IOException {
		final var names = List.of("Östlund", "Ängel", "anna", "Zorn", "Åberg", "Anna");
		final var ids = new ArrayList<String>();
		for (var i = 0; i < names.size(); i++) {
			final var id = "c5100000-0000-4000-8000-00000000000" + i;
			ids.add(id);
			jdbcTemplate.update("""
				insert into customer (id, municipality_id, party_id, party_type, name, protection_level, registry_party_unknown, created)
				values (?, '2281', ?, 'PRIVATE', ?, 'NONE', false, now())""", id, id.replace("c51", "5a1"), names.get(i));
		}
		mark(ids.toArray(String[]::new));
		awaitEmptyQueue();
		openSearch("POST", "/customer-write/_refresh", null);

		final var sorted = transactionTemplate.execute(_ -> Search.session(entityManager).search(CustomerEntity.class)
			.select(f -> f.field("id", String.class))
			.where(f -> f.matchAll())
			.sort(f -> f.field("name_sort").then().field("id"))
			.fetchAllHits());
		// Anna and anna sort equally, so the id decides between them
		assertThat(sorted).containsExactly(ids.get(2), ids.get(5), ids.get(3), ids.get(4), ids.get(1), ids.get(0));

		for (final var phoneNumber : List.of("+46 70-123 45 67", "0046701234567", "070-1234567", "+46 (0)70 123 45 67")) {
			assertThat(normalized("phone", phoneNumber)).isEqualTo("0701234567");
		}
		assertThat(normalized("name_sort", "Åberg")).isEqualTo("{berg");
		assertThat(normalized("name_sort", "Anna")).isEqualTo(normalized("name_sort", "anna"));
	}

	@Test
	void theTestContainerRunsTheSameVersionAsTheEnvironments(@Value("${spring.jpa.properties.hibernate.search.backend.version}") final String environmentVersion)
		throws IOException {
		assertThat(openSearch("GET", "/", null).path("version").path("number").asString())
			.startsWith(environmentVersion.substring("opensearch:".length()) + ".");
	}

	@Test
	void aReindexingRebuildsTheIndexAndEmptiesTheQueue() throws IOException {
		// A failed row that the health reports, and a customer whose document cannot be built
		jdbcTemplate.update("insert into search_index_queue (customer_id, version, attempts, prioritized, created) values (?, 3, 5, false, now())", COMPANY);
		await().atMost(30, SECONDS).until(() -> "RESTRICTED".equals(openSearchHealth().path("status").asString()));
		assertThat(restTemplate.getForEntity("/actuator/health/readiness", String.class).getStatusCode()).isEqualTo(OK);

		final var response = restTemplate.exchange(JOBS, POST, new HttpEntity<>(sentBy()), ReindexJob.class);

		assertThat(response.getStatusCode()).isEqualTo(ACCEPTED);
		final var job = response.getBody();
		assertThat(job).isNotNull();
		assertThat(job.getStatus()).isEqualTo("RUNNING");
		assertThat(job.getCreatedBy()).isEqualTo("joe01doe");
		assertThat(job.getFinished()).isNull();
		assertThat(response.getHeaders().getLocation()).hasToString(JOBS + "/" + job.getId());

		final var completed = awaitJob(job.getId());
		assertThat(completed.getStatus()).isEqualTo("COMPLETED");
		assertThat(completed.getFinished()).isNotNull();
		assertThat(attempts()).isEmpty();
		assertThat(document(COMPANY)).isNotNull();
		assertThat(document(PRIVATE)).isNotNull();
		await().atMost(30, SECONDS).until(() -> "UP".equals(openSearchHealth().path("status").asString()));
	}

	@Test
	void aCustomerThatCannotBeIndexedIsPutInTheQueueAsFailed() {
		jdbcTemplate.update("update note set namespace = 'a.b' where id = '5e500000-0000-4000-8000-000000000002'");

		final var job = restTemplate.exchange(JOBS, POST, new HttpEntity<>(sentBy()), ReindexJob.class).getBody();

		assertThat(awaitJob(job.getId()).getStatus()).isEqualTo("COMPLETED");
		assertThat(attempts()).isEqualTo(Map.of(PRIVATE, 5));
		await().atMost(30, SECONDS).until(() -> "RESTRICTED".equals(openSearchHealth().path("status").asString()));
	}

	@Test
	void aReindexingRebuildsAnIndexThatIsGone() throws IOException {
		Search.mapping(entityManagerFactory).scope(Object.class).schemaManager().dropIfExisting();
		mark(COMPANY);

		// The relay leaves the queue as it is, rather than letting OpenSearch create an index with guessed mappings
		await().atMost(30, SECONDS).until(() -> "RESTRICTED".equals(openSearchHealth().path("status").asString()));
		assertThat(openSearchHealth().path("details").path("index").isString()).isTrue();
		assertThat(attempts()).isEqualTo(Map.of(COMPANY, 0));

		final var job = restTemplate.exchange(JOBS, POST, new HttpEntity<>(sentBy()), ReindexJob.class).getBody();

		assertThat(awaitJob(job.getId()).getStatus()).isEqualTo("COMPLETED");
		assertThat(openSearchClient.indexExists()).isTrue();
		assertThat(document(COMPANY)).isNotNull();
	}

	@Test
	void aReindexingIsRefusedWhileTheLockIsTaken() {
		final var lock = lockProvider.lock(new LockConfiguration(Instant.now(), SearchIndexRelay.LOCK_NAME, Duration.ofMinutes(1), Duration.ZERO)).orElseThrow();
		try {
			final var response = restTemplate.exchange(JOBS, POST, new HttpEntity<>(sentBy()), String.class);

			assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
			assertThat(restTemplate.getForEntity(JOBS, ReindexJob[].class).getBody()).isEmpty();
		} finally {
			lock.unlock();
		}
	}

	@Test
	void aRunningJobWithAnOldHeartbeatIsInterrupted() {
		jdbcTemplate.update("""
			insert into search_reindex_job (id, status, heartbeat, created_by, created)
			values ('7d000000-0000-4000-8000-000000000001', 'RUNNING', now() - interval 6 minute, 'ann02doe', now() - interval 1 hour)""");
		for (var i = 0; i < 11; i++) {
			jdbcTemplate.update("""
				insert into search_reindex_job (id, status, heartbeat, finished, created_by, created)
				values (?, 'COMPLETED', now() - interval 2 day, now() - interval 2 day, 'ann02doe', now() - interval ? day)""", "7d000000-0000-4000-8000-0000000001%02d".formatted(i), 2 + i);
		}

		final var interrupted = restTemplate.getForEntity(JOBS + "/7d000000-0000-4000-8000-000000000001", ReindexJob.class).getBody();
		assertThat(interrupted.getStatus()).isEqualTo("INTERRUPTED");
		assertThat(interrupted.getFinished()).isNotNull();

		final var job = restTemplate.exchange(JOBS, POST, new HttpEntity<>(sentBy()), ReindexJob.class).getBody();
		awaitJob(job.getId());

		final var jobs = restTemplate.getForEntity(JOBS, ReindexJob[].class).getBody();
		// The new job, and the ten latest of the ended jobs, of which the interrupted one is the latest
		assertThat(jobs).hasSize(11);
		assertThat(jobs[0].getId()).isEqualTo(job.getId());
		assertThat(jobs[1].getId()).isEqualTo("7d000000-0000-4000-8000-000000000001");
		assertThat(jobs[1].getStatus()).isEqualTo("INTERRUPTED");
		assertThat(jobs[10].getId()).isEqualTo("7d000000-0000-4000-8000-000000000108");
		assertThat(restTemplate.getForEntity(JOBS + "/7d000000-0000-4000-8000-000000000110", String.class).getStatusCode()).isEqualTo(NOT_FOUND);
	}

	private void mark(final String... customerIds) {
		transactionTemplate.executeWithoutResult(_ -> List.of(customerIds).forEach(customerId -> searchIndexMarker.mark(customerId, false)));
	}

	private void awaitEmptyQueue() {
		await().atMost(30, SECONDS).until(() -> jdbcTemplate.queryForObject("select count(*) from search_index_queue", Integer.class) == 0);
	}

	private Map<String, Integer> attempts() {
		final var attempts = new HashMap<String, Integer>();
		jdbcTemplate.query("select customer_id, attempts from search_index_queue", (RowCallbackHandler) row -> attempts.put(row.getString(1), row.getInt(2)));
		return attempts;
	}

	private ReindexJob awaitJob(final String jobId) {
		return await().atMost(120, SECONDS).until(() -> restTemplate.getForEntity(JOBS + "/" + jobId, ReindexJob.class).getBody(),
			job -> !"RUNNING".equals(job.getStatus()));
	}

	private JsonNode openSearchHealth() {
		return MAPPER.readTree(restTemplate.getForEntity("/actuator/health", String.class).getBody()).path("components").path("openSearch");
	}

	private static HttpHeaders sentBy() {
		final var headers = new HttpHeaders();
		headers.add("X-Sent-By", SENT_BY);
		return headers;
	}

	/**
	 * Maps the contact field of the namespace as a number, so that OpenSearch rejects a document with a contact in it.
	 */
	private void breakNamespace(final String namespace) throws IOException {
		openSearch("PUT", "/customer-write/_mapping", """
			{"properties": {"contacts_ns_%s": {"type": "integer"}}}""".formatted(namespace));
	}

	/**
	 * Makes the cluster refuse writes and changes of its indices with a {@code cluster_block_exception}, as a full disk
	 * does, or lifts the block.
	 */
	private void readOnlyCluster(final boolean readOnly) throws IOException {
		openSearch("PUT", "/_cluster/settings", """
			{"persistent": {"cluster.blocks.read_only": %s}}""".formatted(readOnly ? "true" : "null"));
	}

	/**
	 * @return the document's source, or null if the index does not have it
	 */
	private JsonNode document(final String customerId) throws IOException {
		try {
			return openSearch("GET", "/customer-write/_doc/" + customerId, null).path("_source");
		} catch (final ResponseException e) {
			if (e.getResponse().getStatusLine().getStatusCode() == 404) {
				return null;
			}
			throw e;
		}
	}

	private String normalized(final String normalizer, final String text) throws IOException {
		return openSearch("POST", "/customer-write/_analyze", MAPPER.writeValueAsString(Map.of("normalizer", normalizer, "text", text)))
			.path("tokens").path(0).path("token").asString();
	}

	private JsonNode openSearch(final String method, final String path, final String body) throws IOException {
		final var request = new Request(method, path);
		if (body != null) {
			request.setEntity(new NStringEntity(body, ContentType.APPLICATION_JSON));
		}
		return MAPPER.readTree(openSearchClient.restClient().performRequest(request).getEntity().getContent());
	}
}
