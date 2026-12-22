package se.sundsvall.partyoverview.service.customer;

import generated.se.sundsvall.partyoverview.Protection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.dept44.requestid.RequestId;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.SourceObjectRepository;
import se.sundsvall.partyoverview.service.message.AbstractMessageFlowTest;

import static generated.se.sundsvall.partyoverview.AddressType.POSTAL_ADDRESS;
import static generated.se.sundsvall.partyoverview.ContactChannelType.EMAIL;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.entry;
import static org.springframework.core.NestedExceptionUtils.getMostSpecificCause;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OBJECT_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_OBJECT_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_SOURCE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P1;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P2;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P3;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P4;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOLE_TRADER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOURCE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.address;
import static se.sundsvall.partyoverview.service.message.MessageTestData.channel;
import static se.sundsvall.partyoverview.service.message.MessageTestData.customerDelete;
import static se.sundsvall.partyoverview.service.message.MessageTestData.customerUpdate;
import static se.sundsvall.partyoverview.service.message.MessageTestData.enterpriseParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.privateParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.update;

/**
 * Deletes customers through {@link CustomerService} against the database, as {@code DELETE} on a customer over REST
 * does: what is deleted and kept, the technical log, and messages that change the same customer at the same time.
 */
@ExtendWith(OutputCaptureExtension.class)
class CustomerDeletionFlowTest extends AbstractMessageFlowTest {

	private static final Identifier CALLER = Identifier.create().withType(Identifier.Type.AD_ACCOUNT).withValue("joe01doe").withTypeString("adAccount");
	/** The process list's text of a statement that waits for a row in source_object, as a LIKE pattern */
	private static final String WAITS_FOR_A_SOURCE_OBJECT = "%from source_object %for update%";
	private static final int ER_LOCK_WAIT_TIMEOUT = 1205;

	@Autowired
	private CustomerService customerService;

	@Autowired
	private CustomerRepository customerRepository;

	@Autowired
	private SourceObjectRepository sourceObjectRepository;

	/**
	 * P1 has data from two sources' {@code CUSTOMER} messages, an engagement, a note and a contact person from REST. The
	 * partyId is given in upper case.
	 */
	@Test
	void aDeletionDeletesTheCustomerWithEverythingItOwnsAndMakesItsSourceRowsTombstones() {
		citizenLevels.put(P1, NONE);
		handle(customerUpdate(1, privateParty(P1).withName("Anna").withProtection(Protection.SECRECY_MARKING)
			.withAddresses(new ArrayList<>(List.of(address(POSTAL_ADDRESS, "Post 1"))))
			.withContactChannels(new ArrayList<>(List.of(channel(EMAIL, "anna@x.se"))))));
		handle(OTHER_SOURCE, customerUpdate(7, privateParty(P1).withProtection(Protection.PROTECTED_REGISTRATION)));
		handle(update(1, privateParty(P1, "APPLICANT")));
		final var p1 = customerId(P1);
		jdbcTemplate.update("insert into note (id, customer_id, body, created, created_by, version) values (uuid(), ?, 'A note', now(6), 'joe01doe', 0)", p1);
		insertContact(p1, "REST", P2);
		jdbcTemplate.update("delete from search_index_queue");

		deleteCustomer(P1.toUpperCase(Locale.ROOT));

		assertThat(customer(P1)).isNull();
		Stream.of("customer_address", "customer_asserted_protection", "engagement", "contact", "note")
			.forEach(table -> assertThat(jdbcTemplate.queryForObject("select count(*) from " + table + " where customer_id = ?", Integer.class, p1))
				.as(table).isZero());
		assertThat(sourceObject(SOURCE, P1)).containsEntry("version", 1L).containsEntry("deleted", true);
		assertThat(sourceObject(OTHER_SOURCE, P1)).containsEntry("version", 7L).containsEntry("deleted", true);
		assertThat(sourceObject(SOURCE, OBJECT_ID)).containsEntry("deleted", false);
		assertThat(logRows(MUNICIPALITY_ID, P1)).filteredOn(row -> "CUSTOMER_DELETED".equals(row.get("outcome"))).singleElement().satisfies(row -> assertThat(row)
			.containsEntry("channel", "REST")
			.containsEntry("request_id", REQUEST_ID)
			.containsEntry("performed_by", "joe01doe")
			.containsEntry("message_id", null)
			.containsEntry("source", null)
			.containsEntry("object_type", null)
			.containsEntry("object_id", null)
			.containsEntry("operation", null)
			.containsEntry("source_version", null));
		assertThat(marks()).containsOnlyKeys(p1).containsEntry(p1, true);
	}

	/**
	 * P2 is a customer, and a contact person at P1 in an object from each source, at P1 from REST, at P3 from LegalEntity
	 * and at P1 in another municipality. P2 owns the sole trader, which is a contact person at P4 and whose row there has
	 * P2 as its registry_party_id.
	 */
	@Test
	void aDeletionRemovesThePersonsContactRowsAtOtherCustomersFromEverySource() {
		handle(update(1, privateParty(P2, "APPLICANT")));
		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "CONTACT")).withObjectId(OTHER_OBJECT_ID));
		handle(OTHER_SOURCE, update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "CONTACT")));
		final var p1 = customerId(P1);
		final var p3 = insertCustomer(MUNICIPALITY_ID, P3, "PRIVATE", NONE, P3);
		final var otherMunicipality = insertCustomer(OTHER_MUNICIPALITY_ID, P1, "PRIVATE", NONE, P1);
		final var soleTrader = insertCustomer(MUNICIPALITY_ID, SOLE_TRADER, "ENTERPRISE", NONE, P2);
		final var p4 = insertCustomer(MUNICIPALITY_ID, P4, "PRIVATE", NONE, P4);
		insertContact(p1, "REST", P2);
		insertContact(p3, "LEGAL_ENTITY", P2);
		insertContact(otherMunicipality, SOURCE, P2);
		insertContact(p4, SOURCE, SOLE_TRADER, P2);
		jdbcTemplate.update("delete from search_index_queue");

		deleteCustomer(P2);

		assertThat(customer(P2)).isNull();
		assertThat(contacts(P1)).isEmpty();
		assertThat(contacts(P3)).isEmpty();
		assertThat(jdbcTemplate.queryForObject("select count(*) from contact where customer_id = ?", Integer.class, otherMunicipality)).isEqualTo(1);
		assertThat(customer(SOLE_TRADER)).containsEntry("registry_party_id", P2);
		assertThat(contacts(P4)).singleElement().satisfies(row -> assertThat(row).containsEntry("party_id", SOLE_TRADER));
		assertThat(logRows(MUNICIPALITY_ID, P1)).filteredOn(row -> "CONTACT_REMOVED".equals(row.get("outcome"))).hasSize(3).allSatisfy(row -> assertThat(row)
			.containsEntry("channel", "REST")
			.containsEntry("request_id", REQUEST_ID)
			.containsEntry("performed_by", null)
			.containsEntry("object_type", null)
			.containsEntry("object_id", null)
			.containsEntry("operation", null))
			.extracting(row -> row.get("source")).containsExactlyInAnyOrder(SOURCE, OTHER_SOURCE, "REST");
		assertThat(logRows(MUNICIPALITY_ID, P3)).singleElement().satisfies(row -> assertThat(row)
			.containsEntry("outcome", "CONTACT_REMOVED")
			.containsEntry("source", "LEGAL_ENTITY")
			.containsEntry("request_id", REQUEST_ID));
		assertThat(logRows(MUNICIPALITY_ID, SOLE_TRADER)).isEmpty();
		assertThat(logRows(MUNICIPALITY_ID, P4)).isEmpty();
		assertThat(marks()).containsEntry(p1, true).containsEntry(p3, true).doesNotContainKeys(soleTrader, otherMunicipality, p4);
	}

	@Test
	void aDeletionOfAPersonWhoIsOnlyAContactPersonRemovesTheRows() {
		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "CONTACT")));
		final var p1 = customerId(P1);
		insertContact(p1, "LEGAL_ENTITY", P2);
		assertThat(customer(P2)).isNull();

		deleteCustomer(P2);

		assertThat(contacts(P1)).isEmpty();
		assertThat(logRows(MUNICIPALITY_ID, P1)).filteredOn(row -> "CONTACT_REMOVED".equals(row.get("outcome")))
			.extracting(row -> row.get("source")).containsExactlyInAnyOrder(SOURCE, "LEGAL_ENTITY");
		assertThat(outcomes(P2)).isEmpty();
	}

	/**
	 * The person has a tombstone from an earlier deletion, and a contact row and a customer in another municipality. The
	 * person also has another source's active row without a customer, a state that only SQL gives. The deletion makes
	 * that row a tombstone before it answers 404, so the row shows that the transaction is rolled back.
	 */
	@Test
	void aPersonWhoIsNeitherACustomerNorAContactPersonInTheMunicipalityGives404AndNothingChanges() {
		handle(customerDelete(3, privateParty(P2)));
		jdbcTemplate.update("insert into source_object (id, municipality_id, object_type, object_id, source, version, deleted, created) values (uuid(), ?, 'CUSTOMER', ?, ?, 2, false, now(6))",
			MUNICIPALITY_ID, P2, OTHER_SOURCE);
		final var otherMunicipality = insertCustomer(OTHER_MUNICIPALITY_ID, P1, "PRIVATE", NONE, P1);
		insertCustomer(OTHER_MUNICIPALITY_ID, P2, "PRIVATE", NONE, P2);
		insertContact(otherMunicipality, SOURCE, P2);
		final var tombstone = sourceObject(SOURCE, P2);
		final var active = sourceObject(OTHER_SOURCE, P2);

		assertThatThrownBy(() -> deleteCustomer(P2))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(NOT_FOUND);
				assertThat(problem.getDetail()).isEqualTo("The party is neither a customer nor a contact person at a customer in the municipality");
			});

		assertThat(sourceObject(SOURCE, P2)).isEqualTo(tombstone);
		assertThat(sourceObject(OTHER_SOURCE, P2)).isEqualTo(active).containsEntry("deleted", false);
		assertThat(customer(OTHER_MUNICIPALITY_ID, P2)).isNotNull();
		assertThat(jdbcTemplate.queryForObject("select count(*) from contact where customer_id = ?", Integer.class, otherMunicipality)).isEqualTo(1);
		assertThat(outcomes(P2)).isEmpty();
		assertThat(marks()).isEmpty();
	}

	@Test
	void aDeletionOfAPersonKeepsTheSoleTradersThatThePersonOwns() {
		citizenLevels.put(P2, NONE);
		handle(customerUpdate(1, privateParty(P2)));
		final var soleTrader = insertCustomer(MUNICIPALITY_ID, SOLE_TRADER, "ENTERPRISE", NONE, P2);
		handle(update(1, enterpriseParty(SOLE_TRADER, "APPLICANT")));

		deleteCustomer(P2);

		assertThat(customer(P2)).isNull();
		assertThat(customer(SOLE_TRADER)).containsEntry("id", soleTrader).containsEntry("registry_party_id", P2);
		assertThat(engagement(SOLE_TRADER, SOURCE, OBJECT_ID)).isNotNull();
		assertThat(outcomes(SOLE_TRADER)).isNotEmpty().doesNotContain("CUSTOMER_DELETED");
	}

	/**
	 * A sole trader is deleted with its own partyId, with its engagement and its row as a contact person at P4. P2, who
	 * owns it, is kept with the owner's contact row at P4.
	 */
	@Test
	void aSoleTraderIsDeletedWithItsOwnPartyIdAndTheOwnerIsKept() {
		citizenLevels.put(P2, NONE);
		handle(customerUpdate(1, privateParty(P2)));
		insertCustomer(MUNICIPALITY_ID, SOLE_TRADER, "ENTERPRISE", NONE, P2);
		handle(update(1, enterpriseParty(SOLE_TRADER, "APPLICANT")));
		final var engagementId = engagement(SOLE_TRADER, SOURCE, OBJECT_ID).get("id");
		final var p4 = insertCustomer(MUNICIPALITY_ID, P4, "PRIVATE", NONE, P4);
		insertContact(p4, SOURCE, SOLE_TRADER, P2);
		insertContact(p4, "REST", P2);

		deleteCustomer(SOLE_TRADER);

		assertThat(customer(SOLE_TRADER)).isNull();
		assertThat(jdbcTemplate.queryForObject("select count(*) from engagement where id = ?", Integer.class, engagementId)).isZero();
		assertThat(logRows(MUNICIPALITY_ID, SOLE_TRADER)).filteredOn(row -> "CUSTOMER_DELETED".equals(row.get("outcome"))).singleElement()
			.satisfies(row -> assertThat(row).containsEntry("channel", "REST").containsEntry("performed_by", "joe01doe"));
		assertThat(contacts(P4)).singleElement().satisfies(row -> assertThat(row).containsEntry("party_id", P2).containsEntry("source", "REST"));
		assertThat(outcomes(P4)).containsExactly("CONTACT_REMOVED");
		assertThat(customer(P2)).isNotNull();
		assertThat(sourceObject(SOURCE, P2)).containsEntry("deleted", false);
		assertThat(outcomes(P2)).isNotEmpty().doesNotContain("CUSTOMER_DELETED");
	}

	/**
	 * The deletion over REST keeps the tombstone's version, so a {@code CUSTOMER UPDATE} with that version or an older one
	 * is stale, as after a {@code CUSTOMER DELETE} message, and does not create the customer again.
	 */
	@Test
	void anOlderCustomerUpdateHandledAfterTheDeletionDoesNotCreateTheCustomerAgain() {
		citizenLevels.put(P1, NONE);
		handle(customerUpdate(2, privateParty(P1)));
		deleteCustomer(P1);

		final var sameVersion = handle(customerUpdate(2, privateParty(P1)));
		final var older = handle(customerUpdate(1, privateParty(P1)));

		assertThat(outcomes(P1, sameVersion)).containsExactly("STALE_MESSAGE_IGNORED");
		assertThat(outcomes(P1, older)).containsExactly("STALE_MESSAGE_IGNORED");
		assertThat(customer(P1)).isNull();
		assertThat(sourceObject(SOURCE, P1)).containsEntry("version", 2L).containsEntry("deleted", true);
	}

	/**
	 * The test holds the customer's lock while the deletion waits for it. The customer's row in {@code source_object} is
	 * then already locked by the deletion, so a lock without waiting fails with MariaDB's lock wait timeout.
	 */
	@Test
	void theCustomersSourceRowsAreLockedBeforeTheCustomer() throws Exception {
		citizenLevels.put(P1, NONE);
		handle(customerUpdate(1, privateParty(P1)));
		final var sourceObjectId = sourceObject(SOURCE, P1).get("id");
		final var release = new CountDownLatch(1);
		final var holder = holdLock(LOCK_CUSTOMER, customerId(P1), release, () -> {});

		final var deletion = CompletableFuture.runAsync(() -> deleteCustomer(P1));
		try {
			awaitWaiting(WAITS_FOR_A_CUSTOMER, 1);

			final var probe = catchThrowable(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				_ -> jdbcTemplate.queryForList("select id from source_object where id = ? for update nowait", sourceObjectId)));
			assertThat(getMostSpecificCause(probe)).isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ER_LOCK_WAIT_TIMEOUT));
		} finally {
			release.countDown();
		}
		holder.get(30, SECONDS);
		deletion.get(30, SECONDS);

		assertThat(customer(P1)).isNull();
		assertThat(sourceObject(SOURCE, P1)).containsEntry("deleted", true);
	}

	/**
	 * A {@code CUSTOMER UPDATE} for the customer is applied while the customer is deleted. The test holds the customer's
	 * lock, and the first to start waits for it while holding the customer's row in {@code source_object}, which the
	 * other waits for. Both succeed. A deletion first leaves a tombstone, which the newer update makes the customer's data
	 * again. An update first is deleted with the rest.
	 */
	@ParameterizedTest(name = "the {0} gets the lock first")
	@ValueSource(strings = {
		"DELETE", "UPDATE"
	})
	void aCustomerUpdateAppliedAtTheSameTimeAsTheDeletionSucceedsAsWellAsTheDeletion(final String first) throws Exception {
		citizenLevels.put(P1, NONE);
		handle(customerUpdate(1, privateParty(P1)));
		final var release = new CountDownLatch(1);
		final var holder = holdLock(LOCK_CUSTOMER, customerId(P1), release, () -> {});

		final Runnable deletion = () -> deleteCustomer(P1);
		final Runnable customerUpdate = () -> handle(customerUpdate(2, privateParty(P1)));
		final CompletableFuture<Void> started;
		final CompletableFuture<Void> waiting;
		try {
			started = CompletableFuture.runAsync("DELETE".equals(first) ? deletion : customerUpdate);
			awaitWaiting(WAITS_FOR_A_CUSTOMER, 1);
			waiting = CompletableFuture.runAsync("DELETE".equals(first) ? customerUpdate : deletion);
			awaitWaiting(WAITS_FOR_A_SOURCE_OBJECT, 1);
		} finally {
			release.countDown();
		}
		holder.get(30, SECONDS);
		started.get(30, SECONDS);
		waiting.get(30, SECONDS);

		final var deletedFirst = "DELETE".equals(first);
		assertThat(sourceObject(SOURCE, P1)).containsEntry("version", 2L).containsEntry("deleted", !deletedFirst);
		assertThat(customer(P1) != null).isEqualTo(deletedFirst);
		assertThat(outcomes(P1)).containsOnlyOnce("CUSTOMER_DELETED")
			.filteredOn("CUSTOMER_UPDATED"::equals).hasSize(2);
	}

	/**
	 * Another source's {@code CUSTOMER UPDATE} creates its row in {@code source_object} and commits after the deletion has
	 * locked the customer's rows, but before it locks the customer. The second attempt locks that row too and makes it a
	 * tombstone with the others.
	 */
	@Test
	void aSourceRowCommittedWhileTheCustomerIsDeletedBecomesATombstoneWithIt(final CapturedOutput output) {
		citizenLevels.put(P1, NONE);
		handle(customerUpdate(1, privateParty(P1)));
		final var raced = new AtomicBoolean();
		final MethodInterceptor updateElsewhere = invocation -> {
			final var result = invocation.proceed();
			if ("findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdOrderBySource".equals(invocation.getMethod().getName()) && raced.compareAndSet(false, true)) {
				CompletableFuture.runAsync(() -> handle(OTHER_SOURCE, customerUpdate(4, privateParty(P1)))).join();
			}
			return result;
		};
		final var advised = (Advised) sourceObjectRepository;
		advised.addAdvice(0, updateElsewhere);
		try {
			deleteCustomer(P1);
		} finally {
			advised.removeAdvice(updateElsewhere);
		}

		assertThat(raced).isTrue();
		assertThat(output).contains("The transaction failed in attempt 1 of 3 (PessimisticLockingFailureException)");
		assertThat(customer(P1)).isNull();
		assertThat(sourceObject(SOURCE, P1)).containsEntry("version", 1L).containsEntry("deleted", true);
		assertThat(sourceObject(OTHER_SOURCE, P1)).containsEntry("version", 4L).containsEntry("deleted", true);
		assertThat(logRows(MUNICIPALITY_ID, P1)).filteredOn(row -> "CUSTOMER_DELETED".equals(row.get("outcome"))).singleElement()
			.satisfies(row -> assertThat(row).containsEntry("channel", "REST"));
	}

	/**
	 * The first attempt fails when it deletes the customer, after it has deleted P1's contact rows at P2 and P3 and
	 * written their {@code CONTACT_REMOVED}. The second attempt writes the log rows and marks once, so nothing of the
	 * first attempt is left.
	 */
	@Test
	void aDeletionThatFailsOnADeadlockIsRunAgainWithoutTheFirstAttemptsChanges(final CapturedOutput output) {
		citizenLevels.put(P1, NONE);
		handle(customerUpdate(1, privateParty(P1)));
		handle(update(1, privateParty(P2, "APPLICANT"), privateParty(P1, "CONTACT")));
		final var p1 = customerId(P1);
		final var p2 = customerId(P2);
		final var p3 = insertCustomer(MUNICIPALITY_ID, P3, "PRIVATE", NONE, P3);
		insertContact(p3, "REST", P1);
		assertThat(contacts(P2)).filteredOn(row -> P1.equals(row.get("party_id"))).isNotEmpty();
		jdbcTemplate.update("delete from search_index_queue");
		final var failed = new AtomicBoolean();
		final MethodInterceptor failOnce = invocation -> {
			if ("deleteAllByIdIn".equals(invocation.getMethod().getName()) && failed.compareAndSet(false, true)) {
				throw new CannotAcquireLockException("Deadlock found when trying to get lock");
			}
			return invocation.proceed();
		};
		final var advised = (Advised) customerRepository;
		advised.addAdvice(0, failOnce);
		try {
			deleteCustomer(P1);
		} finally {
			advised.removeAdvice(failOnce);
		}

		assertThat(failed).isTrue();
		assertThat(output).contains("The transaction failed in attempt 1 of 3 (CannotAcquireLockException)");
		assertThat(customer(P1)).isNull();
		assertThat(contacts(P2)).filteredOn(row -> P1.equals(row.get("party_id"))).isEmpty();
		assertThat(contacts(P3)).isEmpty();
		assertThat(logRows(MUNICIPALITY_ID, P1)).filteredOn(row -> "REST".equals(row.get("channel"))).singleElement()
			.satisfies(row -> assertThat(row).containsEntry("outcome", "CUSTOMER_DELETED"));
		assertThat(logRows(MUNICIPALITY_ID, P2)).filteredOn(row -> "CONTACT_REMOVED".equals(row.get("outcome"))).singleElement()
			.satisfies(row -> assertThat(row).containsEntry("source", SOURCE));
		assertThat(logRows(MUNICIPALITY_ID, P3)).singleElement()
			.satisfies(row -> assertThat(row).containsEntry("outcome", "CONTACT_REMOVED").containsEntry("source", "REST"));
		assertThat(marks()).containsOnly(entry(p1, true), entry(p2, true), entry(p3, true));
	}

	private void deleteCustomer(final String partyId) {
		RequestId.init(REQUEST_ID);
		try {
			customerService.deleteCustomer(MUNICIPALITY_ID, partyId, CALLER);
		} finally {
			RequestId.reset();
		}
	}
}
