package se.sundsvall.partyoverview.service.message;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import se.sundsvall.partyoverview.integration.citizen.model.Citizen;

import static generated.se.sundsvall.partyoverview.AddressType.POSTAL_ADDRESS;
import static generated.se.sundsvall.partyoverview.ContactChannelType.EMAIL;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;
import static se.sundsvall.partyoverview.service.message.MessageTestData.MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_OBJECT_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P1;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P2;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P3;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P4;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOLE_TRADER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.address;
import static se.sundsvall.partyoverview.service.message.MessageTestData.channel;
import static se.sundsvall.partyoverview.service.message.MessageTestData.privateParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.update;

/**
 * The acceptance criteria of the message flow for the population register's status: who is looked up, what is written
 * in {@code registry_person}, and which customers are recalculated.
 */
@ExtendWith(OutputCaptureExtension.class)
class MessageFlowProtectionTest extends AbstractMessageFlowTest {

	@Test
	void citizenIsAskedOnlyForPersonsWithoutARowOrWithUnknown() {
		insertRegistryPerson(P1, NONE);
		insertRegistryPerson(P2, UNKNOWN);
		citizenLevels.put(P2, NONE);
		citizenLevels.put(P3, NONE);

		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "APPLICANT"), privateParty(P3, "APPLICANT"), privateParty(P4, "CONTACT")));

		@SuppressWarnings("unchecked")
		final ArgumentCaptor<Collection<String>> asked = ArgumentCaptor.forClass(Collection.class);
		verify(citizenIntegration).getCitizens(eq(MUNICIPALITY_ID), asked.capture());
		assertThat(asked.getValue()).containsExactlyInAnyOrder(P2, P3, P4);
		assertThat(List.of(P1, P2, P3, P4)).allSatisfy(partyId -> assertThat(registryPerson(partyId)).isNotNull());
		assertThat(registryPerson(P2).get("protection")).isEqualTo("NONE");
		assertThat(registryPerson(P4).get("protection")).isEqualTo("UNKNOWN");
		assertThat(customer(P1).get("protection_level")).isEqualTo("NONE");
		assertThat(customer(P2).get("protection_level")).isEqualTo("NONE");
		assertThat(customer(P3).get("protection_level")).isEqualTo("NONE");
		assertThat(customer(P3).get("registry_party_id")).isEqualTo(P3);
	}

	@Test
	void citizensFlagsAreSavedInThePersonsRow() {
		doAnswer(invocation -> Map.of(P1, new Citizen(P1, SECRECY_MARKING, "J", "N", null, List.of())))
			.when(citizenIntegration).getCitizens(anyString(), anyCollection());

		final var messageId = handle(update(1, privateParty(P1, "APPLICANT")));

		assertThat(registryPerson(P1)).satisfies(row -> {
			assertThat(row.get("protection")).isEqualTo("SECRECY_MARKING");
			assertThat(row.get("classified")).isEqualTo("J");
			assertThat(row.get("protected_nr")).isEqualTo("N");
			assertThat(row.get("checked")).isNotNull();
		});
		assertThat(customer(P1).get("protection_level")).isEqualTo("SECRECY_MARKING");
		assertThat(outcomes(P1, messageId)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "ENGAGEMENT_CREATED");
	}

	@ParameterizedTest
	@MethodSource("se.sundsvall.partyoverview.service.message.MessageTestData#noAnswers")
	void aNewCustomerIsCreatedUnknownWithItsDataWhenCitizenDoesNotAnswer(final RuntimeException failure, final CapturedOutput output) {
		doThrow(failure).when(citizenIntegration).getCitizens(anyString(), anyCollection());

		handle(update(1, privateParty(P1, "APPLICANT").withName("Anna").withAddresses(new ArrayList<>(List.of(address(POSTAL_ADDRESS, "Post 1"))))
			.withContactChannels(new ArrayList<>(List.of(channel(EMAIL, "anna@x.se"))))));

		verify(citizenIntegration, times(1)).getCitizens(anyString(), anyCollection());
		assertThat(customer(P1)).satisfies(row -> {
			assertThat(row.get("protection_level")).isEqualTo("UNKNOWN");
			assertThat(row.get("name")).isEqualTo("Anna");
			assertThat(row.get("registry_party_id")).isEqualTo(P1);
		});
		assertThat(customerAddresses(P1)).containsExactly("POSTAL_ADDRESS:Post 1");
		assertThat(contacts(P1)).singleElement().satisfies(row -> assertThat(channels(row.get("id"))).containsExactly("EMAIL:anna@x.se"));
		assertThat(registryPerson(P1)).satisfies(row -> {
			assertThat(row.get("protection")).isEqualTo("UNKNOWN");
			assertThat(row.get("checked")).isNull();
		});
		assertThat(output).contains("Citizen did not answer for the protection of 1 persons in a message from CASE_DATA").doesNotContain(P1);
	}

	@Test
	void anAnswerRecalculatesEveryCustomerOfThePersonAlsoInOtherMunicipalities() {
		insertRegistryPerson(P1, UNKNOWN);
		final var otherId = insertCustomer(OTHER_MUNICIPALITY_ID, P1, "PRIVATE", UNKNOWN, P1);
		final var soleTraderId = insertCustomer(OTHER_MUNICIPALITY_ID, SOLE_TRADER, "ENTERPRISE", UNKNOWN, P1);
		citizenLevels.put(P1, SECRECY_MARKING);

		final var messageId = handle(update(1, privateParty(P1, "APPLICANT")));

		assertThat(customer(P1).get("protection_level")).isEqualTo("SECRECY_MARKING");
		assertThat(outcomes(P1, messageId)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "ENGAGEMENT_CREATED");
		assertThat(customer(OTHER_MUNICIPALITY_ID, P1).get("protection_level")).isEqualTo("SECRECY_MARKING");
		assertThat(customer(OTHER_MUNICIPALITY_ID, SOLE_TRADER).get("protection_level")).isEqualTo("SECRECY_MARKING");
		assertThat(logRows(OTHER_MUNICIPALITY_ID, P1)).singleElement().satisfies(row -> {
			assertThat(row.get("outcome")).isEqualTo("PROTECTION_CHANGED");
			assertThat(row.get("protection_level")).isEqualTo("SECRECY_MARKING");
			assertThat(row.get("channel")).isEqualTo("MESSAGE");
			assertThat(row.get("message_id")).isEqualTo(messageId);
			assertThat(row.get("request_id")).isEqualTo(REQUEST_ID);
			assertThat(row.get("source")).isNull();
			assertThat(row.get("object_type")).isNull();
			assertThat(row.get("object_id")).isNull();
			assertThat(row.get("operation")).isNull();
			assertThat(row.get("source_version")).isNull();
			assertThat(row.get("performed_by")).isNull();
		});
		assertThat(logRows(OTHER_MUNICIPALITY_ID, SOLE_TRADER)).singleElement().satisfies(row -> assertThat(row.get("outcome")).isEqualTo("PROTECTION_CHANGED"));
		assertThat(marks()).containsKeys(customerId(P1), otherId, soleTraderId);
	}

	@Test
	void contactRowsAreNotUpdatedWhenThePersonsLevelChanges() {
		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P3, "CONTACT").withName("Anna")));
		final var before = contacts(P1);
		assertThat(registryPerson(P3).get("protection")).isEqualTo("UNKNOWN");

		citizenLevels.put(P3, SECRECY_MARKING);
		handle(update(1, privateParty(P3, "APPLICANT")).withObjectId(OTHER_OBJECT_ID));

		assertThat(registryPerson(P3).get("protection")).isEqualTo("SECRECY_MARKING");
		assertThat(customer(P3).get("protection_level")).isEqualTo("SECRECY_MARKING");
		assertThat(contacts(P1)).isEqualTo(before);
		assertThat(customer(P1).get("protection_level")).isEqualTo("UNKNOWN");
	}

	/**
	 * The first message's call to Citizen starts first but its answer is written last. It changes neither the person's row
	 * nor the customer's level.
	 */
	@Test
	void anAnswerFromACallThatStartedEarlierChangesNothing() throws Exception {
		final var calls = new AtomicInteger();
		final var firstCallStarted = new CountDownLatch(1);
		final var secondMessageWritten = new CountDownLatch(1);
		doAnswer(invocation -> {
			if (calls.incrementAndGet() == 1) {
				firstCallStarted.countDown();
				assertThat(secondMessageWritten.await(30, SECONDS)).isTrue();
				return Map.of(P1, new Citizen(P1, NONE, "N", "N", null, List.of()));
			}
			return Map.of(P1, new Citizen(P1, SECRECY_MARKING, "J", "J", null, List.of()));
		}).when(citizenIntegration).getCitizens(anyString(), anyCollection());

		final var first = CompletableFuture.runAsync(() -> handle(update(1, privateParty(P1, "APPLICANT"))));
		try {
			assertThat(firstCallStarted.await(30, SECONDS)).isTrue();
			handle(update(1, privateParty(P1, "APPLICANT")).withObjectId(OTHER_OBJECT_ID));
		} finally {
			secondMessageWritten.countDown();
		}
		first.get(30, SECONDS);

		assertThat(registryPerson(P1)).satisfies(row -> {
			assertThat(row.get("protection")).isEqualTo("SECRECY_MARKING");
			assertThat(row.get("classified")).isEqualTo("J");
			assertThat(row.get("protected_nr")).isEqualTo("J");
		});
		assertThat(customer(P1).get("protection_level")).isEqualTo("SECRECY_MARKING");
		assertThat(outcomes(P1)).doesNotContain("PROTECTION_CHANGED");
	}
}
