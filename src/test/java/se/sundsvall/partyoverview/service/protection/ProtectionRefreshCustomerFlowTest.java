package se.sundsvall.partyoverview.service.protection;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.aop.framework.Advised;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;
import static se.sundsvall.partyoverview.service.message.MessageTestData.COMPANY;
import static se.sundsvall.partyoverview.service.message.MessageTestData.MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OBJECT_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OWNER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P1;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P2;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P3;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P4;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOLE_TRADER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOURCE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.privateParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.update;

/**
 * The nightly check's first passes: the customers that have nothing left, and the tombstones for {@code CUSTOMER}
 * (§3.6, §5.4).
 */
@ExtendWith(OutputCaptureExtension.class)
class ProtectionRefreshCustomerFlowTest extends AbstractProtectionRefreshFlowTest {

	private static final String WAITS_FOR_A_PERSON = "%from registry_person %for update%";
	private static final String CUSTOMERS_CLEANED = "customers that had nothing left";

	/**
	 * P1 has nothing left. At P2, P1 is a contact person in a source's object, an officer and a contact person from REST.
	 */
	@Test
	void aCustomerWithNothingLeftIsDeletedWithThePersonsRowsFromTheSources() {
		final var p1 = insertCustomer(MUNICIPALITY_ID, P1, "PRIVATE", NONE, P1);
		insertRegistryPerson(P1, NONE);
		final var p2 = insertCustomer(MUNICIPALITY_ID, P2, "PRIVATE", NONE, P2);
		insertRegistryPerson(P2, NONE);
		insertEngagement(p2, OBJECT_ID);
		insertContact(p2, SOURCE, P1);
		insertContact(p2, "LEGAL_ENTITY", P1);
		insertContact(p2, "REST", P1);
		citizenLevels.put(P1, NONE);
		citizenLevels.put(P2, NONE);

		run();

		assertThat(customer(P1)).isNull();
		assertThat(logRows(MUNICIPALITY_ID, P1)).singleElement().satisfies(row -> assertThat(row)
			.containsEntry("outcome", "CUSTOMER_DELETED")
			.containsEntry("channel", "SCHEDULER")
			.containsEntry("request_id", REQUEST_ID));
		assertThat(contacts(P2)).extracting(row -> row.get("source")).containsExactly("LEGAL_ENTITY", "REST");
		assertThat(logRows(MUNICIPALITY_ID, P2)).singleElement().satisfies(row -> assertThat(row)
			.containsEntry("outcome", "CONTACT_REMOVED")
			.containsEntry("channel", "SCHEDULER")
			.containsEntry("source", SOURCE));
		assertThat(marks()).containsOnly(entry(p1, true), entry(p2, true));
		// The officer's row and the contact person's row from REST still point at P1
		assertThat(registryPerson(P1)).isNotNull();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"ENGAGEMENT", "NOTE", "CONTACT_PERSON_FROM_REST", "CUSTOMER_DATA"
	})
	void aCustomerThatHasSomethingLeftIsKept(final String kept) {
		final var p1 = insertCustomer(MUNICIPALITY_ID, P1, "PRIVATE", NONE, P1);
		insertRegistryPerson(P1, NONE);
		citizenLevels.put(P1, NONE);
		switch (kept) {
			case "ENGAGEMENT" -> insertEngagement(p1, OBJECT_ID);
			case "NOTE" -> insertNote(p1);
			case "CONTACT_PERSON_FROM_REST" -> {
				insertContact(p1, "REST", P2);
				insertRegistryPerson(P2, NONE);
			}
			default -> insertSourceObject("CUSTOMER", P1, false, Instant.now(), null);
		}

		run();

		assertThat(customer(P1)).isNotNull();
		assertThat(outcomes(P1)).isEmpty();
	}

	/**
	 * A tombstone of the customer's data, and officers from the customer's own profile, keep no customer.
	 */
	@ParameterizedTest
	@ValueSource(strings = {
		"TOMBSTONE", "OFFICER"
	})
	void aCustomerThatHasNothingElseIsDeleted(final String only) {
		final var p1 = insertCustomer(MUNICIPALITY_ID, P1, "PRIVATE", NONE, P1);
		insertRegistryPerson(P1, NONE);
		if ("TOMBSTONE".equals(only)) {
			insertSourceObject("CUSTOMER", P1, true, Instant.now(), null);
		} else {
			insertContact(p1, "LEGAL_ENTITY", P2);
		}

		run();

		assertThat(customer(P1)).isNull();
		assertThat(outcomes(P1)).containsExactly("CUSTOMER_DELETED");
	}

	/**
	 * A company with {@code registry_party_unknown}, a sole trader, a person, and a person whose last customer was
	 * deleted earlier in the day: the cleanup deletes the customers, and no one is looked up.
	 */
	@Test
	void whatTheCleanupDeletesIsLeftOutOfTheRestOfTheRun() {
		insertCompany(COMPANY, null, true);
		insertCompany(SOLE_TRADER, OWNER, false);
		insertRegistryPerson(OWNER, NONE);
		insertCustomer(MUNICIPALITY_ID, P1, "PRIVATE", NONE, P1);
		insertRegistryPerson(P1, NONE);
		insertRegistryPerson(P2, NONE);

		run();

		assertThat(customer(COMPANY)).isNull();
		assertThat(customer(SOLE_TRADER)).isNull();
		assertThat(customer(P1)).isNull();
		assertThat(registryPerson(OWNER)).isNull();
		assertThat(registryPerson(P1)).isNull();
		assertThat(registryPerson(P2)).isNull();
		verify(legalEntityIntegration, never()).getLegalEntity(anyString(), anyString());
		assertThat(citizenCalls).isEmpty();
	}

	/**
	 * The first transaction to get the customer's lock wins. When the cleanup gets it first, the message creates the
	 * customer again.
	 */
	@ParameterizedTest(name = "the {0} gets the lock first")
	@ValueSource(strings = {
		"cleanup", "message"
	})
	void aMessageThatGivesAnEmptyCustomerAnEngagementDuringTheCleanupKeepsTheEngagement(final String first, final CapturedOutput output) throws Exception {
		final var p1 = insertCustomer(MUNICIPALITY_ID, P1, "PRIVATE", NONE, P1);
		insertRegistryPerson(P1, NONE);
		citizenLevels.put(P1, NONE);
		final Runnable cleanup = this::run;
		final Runnable message = () -> handle(update(1, privateParty(P1, "APPLICANT")));

		final var release = new CountDownLatch(1);
		final var holder = holdLock(LOCK_CUSTOMER, p1, release, () -> {});
		try {
			final var firstToWait = CompletableFuture.runAsync("cleanup".equals(first) ? cleanup : message);
			awaitWaiting(WAITS_FOR_A_CUSTOMER, 1);
			final var secondToWait = CompletableFuture.runAsync("cleanup".equals(first) ? message : cleanup);
			awaitWaiting(WAITS_FOR_A_CUSTOMER, 2);
			release.countDown();
			firstToWait.get(30, SECONDS);
			secondToWait.get(30, SECONDS);
		} finally {
			release.countDown();
			holder.get(30, SECONDS);
		}

		assertThat(engagement(P1, SOURCE, OBJECT_ID)).isNotNull();
		assertThat(output).contains(CUSTOMERS_CLEANED).doesNotContain("foreign key", "batch in the nightly check");
		// The later pass over the persons runs beside the message, and the two may deadlock there and be run again
		assertThat(output.getOut().split(CUSTOMERS_CLEANED, 2)[0]).doesNotContain("The transaction failed");
		if ("cleanup".equals(first)) {
			assertThat(customerId(P1)).isNotEqualTo(p1);
			assertThat(outcomes(P1)).containsExactlyInAnyOrder("CUSTOMER_DELETED", "CUSTOMER_CREATED", "ENGAGEMENT_CREATED");
		} else {
			assertThat(customerId(P1)).isEqualTo(p1);
			assertThat(outcomes(P1)).containsExactly("ENGAGEMENT_CREATED");
		}
	}

	/**
	 * The cleanup has locked the row of a person that nothing points at when a message writes a customer that points at it.
	 * The two then wait for each other, and the transaction that the database rolls back is run again.
	 */
	@Test
	void aMessageThatPointsAtAPersonWhileItsRowIsDeletedIsAppliedAndThePersonHasARow(final CapturedOutput output) {
		insertRegistryPerson(P1, NONE);
		citizenLevels.put(P1, NONE);
		final var message = new AtomicReference<CompletableFuture<Void>>();
		final MethodInterceptor writeTheCustomerBeforeTheDeletion = invocation -> {
			if ("deleteUnreferencedByIdIn".equals(invocation.getMethod().getName()) && message.get() == null) {
				message.set(CompletableFuture.runAsync(() -> handle(update(1, privateParty(P1, "APPLICANT")))));
				awaitWaiting(WAITS_FOR_A_PERSON, 1);
			}
			return invocation.proceed();
		};
		final var advised = (Advised) registryPersonRepository;
		advised.addAdvice(0, writeTheCustomerBeforeTheDeletion);
		try {
			run();
		} finally {
			advised.removeAdvice(writeTheCustomerBeforeTheDeletion);
		}
		assertThat(message.get()).succeedsWithin(30, SECONDS);

		assertThat(output).contains("The transaction failed in attempt 1 of 3").doesNotContain("batch in the nightly check");
		assertThat(engagement(P1, SOURCE, OBJECT_ID)).isNotNull();
		assertThat(registryPerson(P1)).isNotNull();
	}

	@Test
	void everyCustomerWithNothingLeftIsDeletedAlsoWhenThereAreMoreThanABatch() {
		final var partyIds = IntStream.rangeClosed(1, 5).mapToObj("3f2b1c4d-0000-4000-8000-1000000000%02d"::formatted).toList();
		partyIds.forEach(partyId -> insertCustomer(MUNICIPALITY_ID, partyId, "PRIVATE", NONE, partyId));
		final var kept = insertCustomer(MUNICIPALITY_ID, P1, "PRIVATE", NONE, P1);
		insertNote(kept);
		citizenLevels.put(P1, NONE);

		run();

		partyIds.forEach(partyId -> assertThat(customer(partyId)).isNull());
		assertThat(customer(P1)).isNotNull();
	}

	/**
	 * A tombstone is purged 30 days after it became one: from {@code modified}, and from {@code created} when the row has
	 * no {@code modified}. Five are purged in batches of two.
	 */
	@Test
	void tombstonesForCustomerArePurgedAfter30Days() {
		final var now = Instant.parse("2026-12-17T00:00:00Z");
		setClock(now);
		final var day = Duration.ofDays(1);
		insertSourceObject("CUSTOMER", P1, true, now.minus(day.multipliedBy(60)), now.minus(day.multipliedBy(31)));
		insertSourceObject("CUSTOMER", P2, true, now.minus(day.multipliedBy(31)), null);
		insertSourceObject("CUSTOMER", P3, true, now.minus(day.multipliedBy(30)).minusMillis(1), null);
		insertSourceObject("CUSTOMER", COMPANY, true, now.minus(day.multipliedBy(400)), null);
		insertSourceObject("CUSTOMER", SOLE_TRADER, true, now.minus(day.multipliedBy(40)), now.minus(day.multipliedBy(35)));
		final var kept = List.of(
			insertSourceObject("CUSTOMER", P4, true, now.minus(day.multipliedBy(60)), now.minus(day.multipliedBy(29))),
			insertSourceObject("CUSTOMER", OWNER, true, now.minus(day.multipliedBy(30)), null),
			insertSourceObject("CUSTOMER", "active", false, now.minus(day.multipliedBy(60)), now.minus(day.multipliedBy(60))),
			insertSourceObject("ERRAND", OBJECT_ID, true, now.minus(day.multipliedBy(60)), null));

		run();

		assertThat(jdbcTemplate.queryForList("select id from source_object where municipality_id = ?", String.class, MUNICIPALITY_ID))
			.containsExactlyInAnyOrderElementsOf(kept);
	}

	@Test
	void aPersonWithoutCustomerIsNotCreatedAgainForATombstone() {
		insertSourceObject("CUSTOMER", P1, true, Instant.now(), null);
		insertRegistryPerson(P1, UNKNOWN);

		run();

		assertThat(registryPerson(P1)).isNull();
		assertThat(citizenCalls).isEmpty();
	}
}
