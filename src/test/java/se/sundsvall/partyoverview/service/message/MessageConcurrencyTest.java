package se.sundsvall.partyoverview.service.message;

import generated.se.sundsvall.partyoverview.Protection;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.SourceObjectRepository;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;
import static se.sundsvall.partyoverview.service.message.MessageTestData.MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OBJECT_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_OBJECT_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_SOURCE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P1;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P2;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P3;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P4;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOURCE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.customerDelete;
import static se.sundsvall.partyoverview.service.message.MessageTestData.customerUpdate;
import static se.sundsvall.partyoverview.service.message.MessageTestData.delete;
import static se.sundsvall.partyoverview.service.message.MessageTestData.privateParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.update;

/**
 * The message flow when other transactions change the same customer at the same time.
 */
@ExtendWith(OutputCaptureExtension.class)
class MessageConcurrencyTest extends AbstractMessageFlowTest {

	private static final String WAITS_FOR_A_CUSTOMER = "%from customer %for update%";
	private static final String WAITS_FOR_A_CONTACT_ROW = "%delete%from contact%";
	private static final String LOCK_CUSTOMER = "select id from customer where id = ? for update";

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private CustomerRepository customerRepository;

	@Autowired
	private SourceObjectRepository sourceObjectRepository;

	/**
	 * The object is deleted in its source while a message from another source gives the customer a new engagement. Both
	 * wait for the customer's lock, which the test holds, and get it in the order they started waiting.
	 */
	@ParameterizedTest(name = "the {0} gets the lock first")
	@ValueSource(strings = {
		"DELETE", "UPDATE"
	})
	void aCustomerThatGetsANewEngagementWhileItsObjectIsDeletedIsKept(final String first) throws Exception {
		citizenLevels.put(P1, NONE);
		handle(update(1, privateParty(P1, "APPLICANT")));
		final Runnable deleteObject = () -> handle(delete(2));
		final Runnable newEngagement = () -> handle(OTHER_SOURCE, update(1, privateParty(P1, "APPLICANT")));

		final var release = new CountDownLatch(1);
		final var holder = holdLock(LOCK_CUSTOMER, customerId(P1), release, () -> {});
		try {
			final var firstMessage = CompletableFuture.runAsync("DELETE".equals(first) ? deleteObject : newEngagement);
			awaitWaiting(WAITS_FOR_A_CUSTOMER, 1);
			final var secondMessage = CompletableFuture.runAsync("DELETE".equals(first) ? newEngagement : deleteObject);
			awaitWaiting(WAITS_FOR_A_CUSTOMER, 2);
			release.countDown();
			firstMessage.get(30, SECONDS);
			secondMessage.get(30, SECONDS);
		} finally {
			release.countDown();
			holder.get(30, SECONDS);
		}

		assertThat(customer(P1)).isNotNull();
		assertThat(engagement(P1, OTHER_SOURCE, OBJECT_ID)).isNotNull();
		assertThat(engagement(P1, SOURCE, OBJECT_ID)).isNull();
		assertThat(sourceObject(SOURCE, OBJECT_ID)).containsEntry("deleted", true);
		assertThat(customer(P1))
			.containsEntry("registry_party_id", P1)
			.containsEntry("protection_level", "NONE");
		// The log shows the order: a delete that came first deleted the customer, which the update created again
		if ("DELETE".equals(first)) {
			assertThat(outcomes(P1)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "ENGAGEMENT_CREATED", "ENGAGEMENT_REMOVED", "CUSTOMER_DELETED", "CUSTOMER_CREATED",
				"ENGAGEMENT_CREATED");
		} else {
			assertThat(outcomes(P1)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "ENGAGEMENT_CREATED", "ENGAGEMENT_CREATED", "ENGAGEMENT_REMOVED");
		}
	}

	/**
	 * The customer is deleted in another transaction, with the bulk delete of the automatic deletion, while a message
	 * about an object that the customer has left waits for its lock.
	 */
	@Test
	void aCustomerThatIsDeletedWhileAMessageWaitsIsNotCreatedAgain() throws Exception {
		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "APPLICANT")));
		final var p1 = customerId(P1);

		final var release = new CountDownLatch(1);
		final var holder = holdLock(LOCK_CUSTOMER, p1, release, () -> customerRepository.deleteAllByIdIn(List.of(p1)));
		final String messageId;
		try {
			final var message = CompletableFuture.supplyAsync(() -> handle(update(2, privateParty(P2, "APPLICANT"))));
			awaitWaiting(WAITS_FOR_A_CUSTOMER, 1);
			release.countDown();
			holder.get(30, SECONDS);
			messageId = message.get(30, SECONDS);
		} finally {
			release.countDown();
		}

		assertThat(customer(P1)).isNull();
		assertThat(outcomes(P1, messageId)).isEmpty();
		assertThat(engagement(P2, SOURCE, OBJECT_ID)).isNotNull();
		assertThat(outcomes(P2, messageId)).containsExactly("ENGAGEMENT_UPDATED");
	}

	/**
	 * P2 is deleted automatically, and is a contact person at P3 in another object. Another transaction holds the lock on
	 * that contact row, and then locks the row in {@code registry_person} of P4, the message's contact person. The
	 * message waits for the contact row before it locks P4's row, so the two do not deadlock.
	 */
	@Test
	void anAutomaticDeletionLocksTheContactRowsElsewhereBeforeThePersons(final CapturedOutput output) throws Exception {
		handle(update(1, privateParty(P2, "APPLICANT")));
		handle(update(1, privateParty(P3, "APPLICANT"), privateParty(P2, "CONTACT")).withObjectId(OTHER_OBJECT_ID));
		insertRegistryPerson(P4, NONE);
		final var contactRow = (String) contacts(P3).getFirst().get("id");

		final var release = new CountDownLatch(1);
		final var holder = holdLock("select id from contact where id = ? for update", contactRow, release,
			() -> jdbcTemplate.queryForList("select party_id from registry_person where party_id = ? for update", P4));
		final String messageId;
		try {
			final var message = CompletableFuture.supplyAsync(() -> handle(update(2, privateParty(P1, "APPLICANT"), privateParty(P4, "CONTACT"))));
			awaitWaiting(WAITS_FOR_A_CONTACT_ROW, 1);
			release.countDown();
			holder.get(30, SECONDS);
			messageId = message.get(30, SECONDS);
		} finally {
			release.countDown();
		}

		assertThat(output).doesNotContain("The transaction failed");
		assertThat(customer(P2)).isNull();
		assertThat(contacts(P3)).isEmpty();
		assertThat(outcomes(P3, messageId)).containsExactly("CONTACT_REMOVED");
		assertThat(contacts(P1)).singleElement().satisfies(row -> assertThat(row).containsEntry("party_id", P4));
	}

	/**
	 * Citizen answers for P1. Another transaction holds the lock on P1's customer in another municipality, and then locks
	 * P1's row in {@code registry_person}. The message waits for that customer before it locks the row, so the two do not
	 * deadlock, and the customer's level is recalculated.
	 */
	@Test
	void theCustomersAreLockedBeforeThePersonsRow(final CapturedOutput output) throws Exception {
		insertRegistryPerson(P1, UNKNOWN);
		final var otherCustomer = insertCustomer(OTHER_MUNICIPALITY_ID, P1, "PRIVATE", UNKNOWN, P1);
		citizenLevels.put(P1, SECRECY_MARKING);

		final var release = new CountDownLatch(1);
		final var holder = holdLock(LOCK_CUSTOMER, otherCustomer, release,
			() -> jdbcTemplate.queryForList("select party_id from registry_person where party_id = ? for update", P1));
		final String messageId;
		try {
			final var message = CompletableFuture.supplyAsync(() -> handle(update(1, privateParty(P1, "APPLICANT"))));
			awaitWaiting(WAITS_FOR_A_CUSTOMER, 1);
			release.countDown();
			holder.get(30, SECONDS);
			messageId = message.get(30, SECONDS);
		} finally {
			release.countDown();
		}

		assertThat(output).doesNotContain("The transaction failed");
		assertThat(customer(P1)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(customer(OTHER_MUNICIPALITY_ID, P1)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(logRows(OTHER_MUNICIPALITY_ID, P1)).singleElement().satisfies(row -> {
			assertThat(row)
				.containsEntry("outcome", "PROTECTION_CHANGED")
				.containsEntry("message_id", messageId);
		});
	}

	/**
	 * Another transaction creates the customer and commits after the message found no customer but before the message
	 * creates it. The message's insert gives a duplicate key, and the second attempt applies the message.
	 */
	@Test
	void aDuplicateKeyFromACustomerCreatedAtTheSameTimeIsRunAgain(final CapturedOutput output) {
		citizenLevels.put(P1, NONE);
		final var raced = new AtomicBoolean();
		final MethodInterceptor createElsewhere = invocation -> {
			final var result = invocation.proceed();
			if ("findForUpdateByMunicipalityIdAndPartyId".equals(invocation.getMethod().getName()) && P1.equals(invocation.getArguments()[1])
				&& ((Optional<?>) result).isEmpty() && raced.compareAndSet(false, true)) {
				CompletableFuture.runAsync(() -> insertCustomer(MUNICIPALITY_ID, P1, "PRIVATE", NONE, P1)).join();
			}
			return result;
		};
		final var advised = (Advised) customerRepository;
		advised.addAdvice(0, createElsewhere);
		final String messageId;
		try {
			messageId = handle(update(1, privateParty(P1, "APPLICANT")));
		} finally {
			advised.removeAdvice(createElsewhere);
		}

		assertThat(raced).isTrue();
		assertThat(output).contains("The transaction failed in attempt 1 of 3");
		assertThat(engagement(P1, SOURCE, OBJECT_ID)).isNotNull();
		assertThat(outcomes(P1, messageId)).containsExactly("ENGAGEMENT_CREATED");
		assertThat(jdbcTemplate.queryForObject("select count(*) from customer where municipality_id = ? and party_id = ?", Integer.class, MUNICIPALITY_ID, P1))
			.isOne();
	}

	/**
	 * Another source's {@code CUSTOMER UPDATE} creates its row in {@code source_object} and commits after the
	 * {@code CUSTOMER DELETE} has locked the customer's rows, but before it locks the customer. The second attempt locks
	 * that row too and makes it a tombstone with the others.
	 */
	@Test
	void aCustomerRowCommittedWhileTheCustomerIsDeletedBecomesATombstoneWithIt(final CapturedOutput output) {
		citizenLevels.put(P1, NONE);
		handle(customerUpdate(1, privateParty(P1)));
		final var raced = new AtomicBoolean();
		final MethodInterceptor updateElsewhere = invocation -> {
			final var result = invocation.proceed();
			if ("findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdOrderBySource".equals(invocation.getMethod().getName()) && raced.compareAndSet(false, true)) {
				CompletableFuture.runAsync(() -> handle(OTHER_SOURCE, customerUpdate(1, privateParty(P1).withProtection(Protection.SECRECY_MARKING)))).join();
			}
			return result;
		};
		final var advised = (Advised) sourceObjectRepository;
		advised.addAdvice(0, updateElsewhere);
		final String messageId;
		try {
			messageId = handle(customerDelete(2, privateParty(P1)));
		} finally {
			advised.removeAdvice(updateElsewhere);
		}

		assertThat(raced).isTrue();
		assertThat(output).contains("The transaction failed in attempt 1 of 3 (PessimisticLockingFailureException)");
		assertThat(customer(P1)).isNull();
		assertThat(sourceObject(SOURCE, P1)).containsEntry("version", 2L).containsEntry("deleted", true);
		assertThat(sourceObject(OTHER_SOURCE, P1)).containsEntry("version", 1L).containsEntry("deleted", true);
		assertThat(outcomes(P1, messageId)).containsExactly("CUSTOMER_DELETED");
	}

	/**
	 * Locks a row in a transaction of its own, and keeps the lock until it is released.
	 *
	 * @param  lockSql      the statement that locks the row by its id
	 * @param  beforeCommit run in the transaction when the lock is released
	 * @return              the transaction, which completes when it is committed
	 */
	private CompletableFuture<Void> holdLock(final String lockSql, final String id, final CountDownLatch release, final Runnable beforeCommit) throws InterruptedException {
		final var locked = new CountDownLatch(1);
		final var holder = CompletableFuture.runAsync(() -> new TransactionTemplate(transactionManager).executeWithoutResult(_ -> {
			jdbcTemplate.queryForList(lockSql, id);
			locked.countDown();
			try {
				assertThat(release.await(30, SECONDS)).isTrue();
			} catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IllegalStateException(e);
			}
			beforeCommit.run();
		}));
		assertThat(locked.await(30, SECONDS)).isTrue();
		return holder;
	}

	private void awaitWaiting(final String statement, final int count) {
		await().atMost(30, SECONDS).pollInterval(20, MILLISECONDS).until(() -> jdbcTemplate.queryForObject(
			"select count(*) from information_schema.processlist where id <> connection_id() and info like ?", Integer.class, statement) >= count);
	}
}
