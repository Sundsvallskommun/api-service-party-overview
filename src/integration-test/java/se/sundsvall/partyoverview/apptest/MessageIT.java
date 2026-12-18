package se.sundsvall.partyoverview.apptest;

import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatusCode;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import se.sundsvall.dept44.test.AbstractAppTest;
import se.sundsvall.dept44.test.annotation.wiremock.WireMockAppTestSuite;
import se.sundsvall.partyoverview.Application;

import static java.util.concurrent.TimeUnit.SECONDS;
import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.amqp.core.MessageProperties.BATCH_FORMAT_LENGTH_HEADER4;
import static org.springframework.amqp.core.MessageProperties.SPRING_BATCH_FORMAT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.OK;

/**
 * The sources' queue against a real broker, declared as rabbitmq-topology declares it: the shared topic exchange, the
 * quorum queue with single active consumer bound with {@code #}, its dead letter queue, the queue's policy and the
 * base policy. The exchange's alternate exchange is left out, since party-overview never sees it. The service
 * consumes with an AMQP user of its own, with read on the queue and the dead letter queue only.
 * <p>
 * Everything is in one class, since {@code @DynamicPropertySource} gives a Spring context of its own (§10). The methods
 * run in name order, and the first one starts the context before the user and the queues exist. The others create them
 * when they are missing, so that each can also run alone.
 */
@WireMockAppTestSuite(files = "classpath:/MessageIT/", classes = Application.class)
@Sql({
	"/db/scripts/truncate.sql",
	"/db/scripts/testdata-message.sql"
})
@ExtendWith(OutputCaptureExtension.class)
class MessageIT extends AbstractAppTest {

	// The version in the test environment and production
	private static final RabbitMQContainer BROKER = new RabbitMQContainer("rabbitmq:4.4.0-management");

	private static final String EXCHANGE = "api-fabriken.crm-object";
	private static final String QUEUE = "api-fabriken.party-overview.crm-object";
	private static final String DEAD_LETTER_QUEUE = QUEUE + ".dlq";
	private static final String USER = "api-fabriken-party-overview";
	private static final String PASSWORD = "the-password";
	private static final String LIMITS = """
		"dead-letter-strategy": "at-least-once", "overflow": "reject-publish", "max-length": 1000000, "max-length-bytes": 2147483648""";
	private static final String BASE_POLICY = "{" + LIMITS + "}";
	private static final String POLICY = """
		{"dead-letter-exchange": "", "dead-letter-routing-key": "%s", "delivery-limit": 5, %s}""".formatted(DEAD_LETTER_QUEUE, LIMITS);
	private static final long WAIT_SECONDS = 60;

	private static final String ERRAND_CUSTOMER = "d1000000-0000-4000-8000-000000000001";
	private static final String ERRAND_CUSTOMER_BY_LEGAL_ID = "d1000000-0000-4000-8000-000000000003";
	private static final String ASSET_CUSTOMER = "d1000000-0000-4000-8000-000000000004";
	private static final String CONTRACT_CUSTOMER = "d1000000-0000-4000-8000-000000000005";
	private static final String CUSTOMER = "d1000000-0000-4000-8000-000000000006";
	private static final String UNKNOWN_SOURCE_CUSTOMER = "d1000000-0000-4000-8000-000000000007";
	// In legal-id-as-number-update.json, and fictional. A log line masks it, so the test is about stack traces and MDC
	private static final String LEGAL_ID_IN_THE_LOG_TEST = "198001019999";

	private static final RabbitAdmin ADMIN;
	private static final RabbitTemplate BROKER_TEMPLATE;
	private static final TopicExchange TOPIC = new TopicExchange(EXCHANGE);

	static {
		BROKER.start();

		final var connectionFactory = new CachingConnectionFactory(BROKER.getHost(), BROKER.getAmqpPort());
		connectionFactory.setUsername(BROKER.getAdminUsername());
		connectionFactory.setPassword(BROKER.getAdminPassword());
		ADMIN = new RabbitAdmin(connectionFactory);
		BROKER_TEMPLATE = new RabbitTemplate(connectionFactory);
		// Publishers write to the exchange whether party-overview's queue exists or not
		ADMIN.declareExchange(TOPIC);
	}

	@DynamicPropertySource
	static void broker(final DynamicPropertyRegistry registry) {
		registry.add("dept44.rabbitmq.enabled", () -> true);
		// IPv4, since localhost also resolves to ::1, where the broker's port is not forwarded. The client tries every
		// address and reports the last failure, which would hide the broker's refused login while the user is missing.
		registry.add("spring.rabbitmq.host", MessageIT::brokerIpv4Address);
		registry.add("spring.rabbitmq.listener.direct.auto-startup", () -> true);
		registry.add("spring.rabbitmq.port", BROKER::getAmqpPort);
		registry.add("spring.rabbitmq.username", () -> USER);
		registry.add("spring.rabbitmq.password", () -> PASSWORD);
	}

	private static String brokerIpv4Address() {
		try {
			return Arrays.stream(InetAddress.getAllByName(BROKER.getHost()))
				.filter(Inet4Address.class::isInstance)
				.map(InetAddress::getHostAddress)
				.findFirst()
				.orElseThrow();
		} catch (final UnknownHostException e) {
			throw new IllegalStateException(e);
		}
	}

	@BeforeEach
	void purge() {
		if (ADMIN.getQueueInfo(QUEUE) != null) {
			ADMIN.purgeQueue(QUEUE);
		}
		if (ADMIN.getQueueInfo(DEAD_LETTER_QUEUE) != null) {
			ADMIN.purgeQueue(DEAD_LETTER_QUEUE);
		}
	}

	@Test
	void test01_startsWithoutUserAndQueue() throws Exception {
		assertThat(restTemplate.getForEntity("/2281/party-roles", String.class).getStatusCode()).isEqualTo(OK);
		assertThatJson(health("/liveness")).node("status").isEqualTo("UP");
		assertThatJson(health("/readiness")).node("status").isEqualTo("UP");
		await().atMost(WAIT_SECONDS, SECONDS).untilAsserted(() -> {
			final var deadLetter = health("/deadLetter");
			assertThatJson(deadLetter).node("status").isEqualTo("DOWN");
			// The broker refuses the login, which the direct container retries
			assertThatJson(deadLetter).node("details.error").asString().contains("ACCESS_REFUSED");
		});

		createUser();
		await().atMost(WAIT_SECONDS, SECONDS).untilAsserted(() -> assertThatJson(health("/deadLetter")).isEqualTo(Map.of(
			"status", "DOWN",
			"details", Map.of(QUEUE, "missing", DEAD_LETTER_QUEUE, "missing"))));

		declareQueues();
		await().atMost(WAIT_SECONDS, SECONDS).untilAsserted(() -> assertThatJson(health("/deadLetter")).isEqualTo("{\"status\": \"UP\"}"));

		publish("CASE_DATA", "customer.update", "customer-update");

		awaitStatus("/2281/customers/" + CUSTOMER, OK);
		assertThatJson(health("/liveness")).node("status").isEqualTo("UP");
	}

	@Test
	void test02_appliesAnErrand() throws Exception {
		givenTheTopology();
		setupCall().withMaxVerificationDelayInSeconds((int) WAIT_SECONDS);

		// A citizen as the producer's actor. Citizen's stub matches only without X-Sent-By, which dept44 would forward from
		// the thread, and set in the MDC with it
		publish("SUPPORT_MANAGEMENT", "errand.update", "errand-update", properties -> properties.setHeader("X-Sent-By", "d1000000-0000-4000-8000-0000000000aa; type=partyId"));

		verifyStubs();
		awaitStatus("/2281/customers/" + ERRAND_CUSTOMER, OK);
		final var engagements = get("/2281/customers/" + ERRAND_CUSTOMER + "/engagements");
		assertThatJson(engagements).inPath("content[*].objectId").isArray().containsExactly("errand-1");
		assertThatJson(engagements).inPath("content[0].objectType").isEqualTo("ERRAND");
		assertThatJson(engagements).inPath("content[0].source").isEqualTo("SUPPORT_MANAGEMENT");
		assertThatJson(engagements).inPath("content[0].contactPersons[*].name").isArray().containsExactly("Kim Kontakt");
		// The legalId was mapped with Citizen
		assertThatJson(get("/2281/customers/" + ERRAND_CUSTOMER_BY_LEGAL_ID + "/engagements")).inPath("content[*].objectId").isArray().containsExactly("errand-1");

		publish("SUPPORT_MANAGEMENT", "errand.delete", "errand-delete");

		// Without the errand the customers have nothing left and are deleted
		awaitStatus("/2281/customers/" + ERRAND_CUSTOMER, NOT_FOUND);
		awaitStatus("/2281/customers/" + ERRAND_CUSTOMER_BY_LEGAL_ID, NOT_FOUND);
	}

	@Test
	void test03_appliesAnAsset() throws Exception {
		appliesAndDeletes("PARTY_ASSETS", "asset", "ASSET", ASSET_CUSTOMER);
	}

	@Test
	void test04_appliesAContract() throws Exception {
		appliesAndDeletes("CONTRACT", "contract", "CONTRACT", CONTRACT_CUSTOMER);
	}

	@Test
	void test05_appliesACustomer() throws Exception {
		givenTheTopology();

		publish("CASE_DATA", "customer.update", "customer-update");

		awaitStatus("/2281/customers/" + CUSTOMER, OK);
		assertThatJson(get("/2281/customers/" + CUSTOMER)).inPath("name").isEqualTo("Kurt Kund");

		publish("CASE_DATA", "customer.delete", "customer-delete");

		awaitStatus("/2281/customers/" + CUSTOMER, NOT_FOUND);
	}

	@Test
	void test06_deadLettersMessagesThatBreakTheContract(final CapturedOutput output) throws Exception {
		givenTheTopology();

		final var requiredHeaders = List.of("cloudEvents:specversion", "cloudEvents:id", "cloudEvents:source", "cloudEvents:type");

		publish("SUPPORT_MANAGEMENT", "errand.update", "invalid-update");
		// CUSTOMER's partyId in base64, which only the strict reading of the body refuses. Jackson's own reading would
		// create CUSTOMER
		publish("CASE_DATA", "customer.update", "wrong-type-update");
		// A personal identity number as a number, which Jackson's own messages would quote
		publish("CASE_DATA", "customer.update", "legal-id-as-number-update");
		publish("CASE_DATA", "customer.update", "customer-update", properties -> properties.setMessageId(null));
		for (final var header : requiredHeaders) {
			publish("CASE_DATA", "customer.update", "customer-update", properties -> properties.getHeaders().remove(header));
		}
		final var deadLetters = 4 + requiredHeaders.size();

		await().atMost(WAIT_SECONDS, SECONDS).until(() -> messageCount(DEAD_LETTER_QUEUE) == deadLetters);
		await().atMost(WAIT_SECONDS, SECONDS).untilAsserted(() -> assertThatJson(health("/deadLetter")).isEqualTo(Map.of(
			"status", "DOWN",
			"details", Map.of(DEAD_LETTER_QUEUE, deadLetters))));
		// Dead letters alert, but the service keeps taking traffic
		assertThatJson(health("/readiness")).node("status").isEqualTo("UP");
		assertThat(restTemplate.getForEntity("/2281/customers/" + CUSTOMER, String.class).getStatusCode()).isEqualTo(NOT_FOUND);
		assertThat(output).contains("The body breaks the message contract at /parties/0/partyId, which must be a UUID");
		assertThat(output).contains("The body breaks the message contract at /parties/0/legalId, which must be a string");
		// Not in a stack trace or an MDC field, which the PII masking does not cover
		assertThat(output).doesNotContain(LEGAL_ID_IN_THE_LOG_TEST);
	}

	@Test
	void test07_skipsAnUnknownSource(final CapturedOutput output) throws Exception {
		givenTheTopology();
		final var requestId = UUID.randomUUID().toString();

		// A CUSTOMER message is applied without the source's roles, so it would create the customer if it were applied
		publish("ANOTHER_CONSUMERS_SOURCE", "customer.update", "unknown-source-update", properties -> properties.setHeader("x-request-id", requestId));
		// The queue delivers in order, so the message is handled once the next one is applied
		publish("CASE_DATA", "customer.update", "customer-update");

		awaitStatus("/2281/customers/" + CUSTOMER, OK);
		awaitAcknowledged(output, requestId);
		assertThat(restTemplate.getForEntity("/2281/customers/" + UNKNOWN_SOURCE_CUSTOMER, String.class).getStatusCode()).isEqualTo(NOT_FOUND);
	}

	@Test
	void test08_appliesAMessageMovedBackFromTheDeadLetterQueue() throws Exception {
		givenTheTopology();

		// As RabbitMQ Management's "Move messages" does: on the default exchange, with the queue's name as routing key
		BROKER_TEMPLATE.send("", QUEUE, message("CASE_DATA", "customer.update", "customer-update", _ -> {}));

		awaitStatus("/2281/customers/" + CUSTOMER, OK);
	}

	@Test
	void test09_logsEveryMessageWithItsRequestId(final CapturedOutput output) throws Exception {
		givenTheTopology();

		// A UUID, as the sources send it: the request id is printed from the MDC, which the PII masking leaves as it is
		final var requestId = UUID.randomUUID().toString();
		publish("CASE_DATA", "customer.update", "customer-update", properties -> properties.setHeader("x-request-id", requestId));

		awaitStatus("/2281/customers/" + CUSTOMER, OK);
		await().atMost(WAIT_SECONDS, SECONDS).untilAsserted(() -> assertThat(output.getOut().lines()
			.filter(line -> line.contains("se.sundsvall.dept44.rabbitmq.messages") && line.contains(requestId))
			.filter(line -> line.contains(QUEUE)))
			.isNotEmpty());
	}

	/**
	 * Spring AMQP splits a message with the header springBatchFormat into fragments before the listener sees it, and the
	 * header comes from the publisher. A JSON body is no batch, so the split fails, and the message would be dead-lettered
	 * whatever its source.
	 */
	@Test
	void test10_readsAMessageWithTheBatchHeaderAsOneMessage(final CapturedOutput output) throws Exception {
		givenTheTopology();
		final var requestId = UUID.randomUUID().toString();

		publish("ANOTHER_CONSUMERS_SOURCE", "customer.update", "unknown-source-update", properties -> {
			properties.setHeader(SPRING_BATCH_FORMAT, BATCH_FORMAT_LENGTH_HEADER4);
			properties.setHeader("x-request-id", requestId);
		});
		publish("CASE_DATA", "customer.update", "customer-update", properties -> properties.setHeader(SPRING_BATCH_FORMAT, BATCH_FORMAT_LENGTH_HEADER4));

		awaitStatus("/2281/customers/" + CUSTOMER, OK);
		awaitAcknowledged(output, requestId);
		assertThat(restTemplate.getForEntity("/2281/customers/" + UNKNOWN_SOURCE_CUSTOMER, String.class).getStatusCode()).isEqualTo(NOT_FOUND);
	}

	/**
	 * An UPDATE gives the customer an engagement in the object, and a DELETE removes it, and with it the customer, who
	 * has nothing else.
	 */
	private void appliesAndDeletes(final String source, final String messages, final String objectType, final String customer) throws Exception {
		givenTheTopology();
		final var objectId = messages + "-1";

		publish(source, messages + ".update", messages + "-update");

		awaitStatus("/2281/customers/" + customer, OK);
		final var engagements = get("/2281/customers/" + customer + "/engagements");
		assertThatJson(engagements).inPath("content[*].objectId").isArray().containsExactly(objectId);
		assertThatJson(engagements).inPath("content[0].objectType").isEqualTo(objectType);

		publish(source, messages + ".delete", messages + "-delete");

		awaitStatus("/2281/customers/" + customer, NOT_FOUND);
	}

	private String health(final String path) {
		return restTemplate.getForEntity("/actuator/health" + path, String.class).getBody();
	}

	private String get(final String path) {
		final var response = restTemplate.getForEntity(path, String.class);
		assertThat(response.getStatusCode()).isEqualTo(OK);
		return response.getBody();
	}

	/**
	 * The starter's line for the message: acknowledged, and so not dead-lettered.
	 */
	private void awaitAcknowledged(final CapturedOutput output, final String requestId) {
		await().atMost(WAIT_SECONDS, SECONDS).untilAsserted(() -> assertThat(output.getOut().lines()
			.filter(line -> line.contains("se.sundsvall.dept44.rabbitmq.messages") && line.contains(requestId)))
			.singleElement().asString().contains("was acknowledged"));
	}

	private void awaitStatus(final String path, final HttpStatusCode status) {
		await().atMost(WAIT_SECONDS, SECONDS)
			.untilAsserted(() -> assertThat(restTemplate.getForEntity(path, String.class).getStatusCode()).isEqualTo(status));
	}

	private static long messageCount(final String queue) {
		return ADMIN.getQueueInfo(queue).getMessageCount();
	}

	private static void publish(final String source, final String type, final String file) throws IOException {
		publish(source, type, file, _ -> {});
	}

	/**
	 * Published with the type as routing key, as the source does. party-overview does not check it (decision 80).
	 */
	private static void publish(final String source, final String type, final String file, final Consumer<MessageProperties> change) throws IOException {
		BROKER_TEMPLATE.send(EXCHANGE, type, message(source, type, file, change));
	}

	/**
	 * A message with the headers of §3.1, which the given change then breaks or adds to.
	 */
	private static Message message(final String source, final String type, final String file, final Consumer<MessageProperties> change)
		throws IOException {
		final var messageId = UUID.randomUUID().toString();
		final var properties = new MessageProperties();
		properties.setMessageId(messageId);
		properties.setContentType("application/json");
		properties.setHeader("cloudEvents:specversion", "1.0");
		properties.setHeader("cloudEvents:id", messageId);
		properties.setHeader("cloudEvents:source", source);
		properties.setHeader("cloudEvents:type", type);
		change.accept(properties);
		return new Message(body(file), properties);
	}

	private static byte[] body(final String file) throws IOException {
		try (InputStream stream = MessageIT.class.getResourceAsStream("/MessageIT/messages/" + file + ".json")) {
			return stream.readAllBytes();
		}
	}

	private static void givenTheTopology() throws Exception {
		createUser();
		if (ADMIN.getQueueInfo(QUEUE) == null) {
			declareQueues();
		}
	}

	/**
	 * The service's AMQP user, as rabbitmq-topology creates it: read on its queue and its dead letter queue, and neither
	 * write nor configure. An existing user is left as it is.
	 */
	private static void createUser() throws Exception {
		final var users = BROKER.execInContainer("rabbitmqctl", "list_users", "--quiet");
		if (users.getStdout().contains(USER)) {
			return;
		}
		exec("rabbitmqctl", "add_user", USER, PASSWORD);
		exec("rabbitmqctl", "set_permissions", "-p", "/", USER, "^$", "^$", "^" + QUEUE.replace(".", "\\.") + "(\\.dlq)?$");
	}

	private static void declareQueues() throws Exception {
		final Queue queue = QueueBuilder.durable(QUEUE).quorum().singleActiveConsumer().build();
		ADMIN.declareQueue(queue);
		ADMIN.declareQueue(QueueBuilder.durable(DEAD_LETTER_QUEUE).quorum().build());
		final Binding binding = BindingBuilder.bind(queue).to(TOPIC).with("#");
		ADMIN.declareBinding(binding);
		// The base policy for every queue in api-fabriken, which the dead letter queue keeps, and the queue's own
		exec("rabbitmqctl", "set_policy", "--apply-to", "queues", "--priority", "0", "api-fabriken.baseline", "^api-fabriken\\.", BASE_POLICY);
		exec("rabbitmqctl", "set_policy", "--apply-to", "queues", "--priority", "10", "party-overview",
			"^" + QUEUE.replace(".", "\\.") + "$", POLICY);
	}

	private static void exec(final String... command) throws Exception {
		final var result = BROKER.execInContainer(command);
		assertThat(result.getExitCode()).as("%s: %s", String.join(" ", command), result.getStderr()).isZero();
	}
}
