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
		assertThat(registryPerson(P2)).containsEntry("protection", "NONE");
		assertThat(registryPerson(P4)).containsEntry("protection", "UNKNOWN");
		assertThat(customer(P1)).containsEntry("protection_level", "NONE");
		assertThat(customer(P2)).containsEntry("protection_level", "NONE");
		assertThat(customer(P3))
			.containsEntry("protection_level", "NONE")
			.containsEntry("registry_party_id", P3);
	}

	@Test
	void citizensFlagsAreSavedInThePersonsRow() {
		doAnswer(invocation -> Map.of(P1, new Citizen(P1, SECRECY_MARKING, "J", "N", null, List.of())))
			.when(citizenIntegration).getCitizens(anyString(), anyCollection());

		final var messageId = handle(update(1, privateParty(P1, "APPLICANT")));

		assertThat(registryPerson(P1)).satisfies(row -> {
			assertThat(row)
				.containsEntry("protection", "SECRECY_MARKING")
				.containsEntry("classified", "J")
				.containsEntry("protected_nr", "N");
			assertThat(row.get("checked")).isNotNull();
		});
		assertThat(customer(P1)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(outcomes(P1, messageId)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "ENGAGEMENT_CREATED", "PROTECTION_CHANGED");
	}

	@Test
	void aNewCustomersFirstLevelIsLoggedUnlessItIsNone() {
		citizenLevels.put(P1, SECRECY_MARKING);
		citizenLevels.put(P2, NONE);

		final var messageId = handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "APPLICANT"), privateParty(P3, "APPLICANT")));

		assertThat(logRows(MUNICIPALITY_ID, P1)).filteredOn(row -> "PROTECTION_CHANGED".equals(row.get("outcome"))).singleElement().satisfies(row -> {
			assertThat(row)
				.containsEntry("protection_level", "SECRECY_MARKING")
				.containsEntry("channel", "MESSAGE")
				.containsEntry("message_id", messageId)
				.containsEntry("source", "CASE_DATA")
				.containsEntry("object_id", "errand-1");
		});
		assertThat(outcomes(P2, messageId)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "ENGAGEMENT_CREATED");
		assertThat(outcomes(P3, messageId)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "ENGAGEMENT_CREATED", "PROTECTION_CHANGED");
		assertThat(customer(P3)).containsEntry("protection_level", "UNKNOWN");

		final var secondId = handle(update(2, privateParty(P1, "APPLICANT"), privateParty(P2, "APPLICANT"), privateParty(P3, "APPLICANT")));

		assertThat(outcomes(P1, secondId)).containsExactly("ENGAGEMENT_UPDATED");
		assertThat(outcomes(P3, secondId)).containsExactly("ENGAGEMENT_UPDATED");
	}

	@ParameterizedTest
	@MethodSource("se.sundsvall.partyoverview.service.message.MessageTestData#noAnswers")
	void aNewCustomerIsCreatedUnknownWithItsDataWhenCitizenDoesNotAnswer(final RuntimeException failure, final CapturedOutput output) {
		doThrow(failure).when(citizenIntegration).getCitizens(anyString(), anyCollection());

		handle(update(1, privateParty(P1, "APPLICANT").withName("Anna").withAddresses(new ArrayList<>(List.of(address(POSTAL_ADDRESS, "Post 1"))))
			.withContactChannels(new ArrayList<>(List.of(channel(EMAIL, "anna@x.se"))))));

		verify(citizenIntegration, times(1)).getCitizens(anyString(), anyCollection());
		assertThat(customer(P1)).satisfies(row -> {
			assertThat(row)
				.containsEntry("protection_level", "UNKNOWN")
				.containsEntry("name", "Anna")
				.containsEntry("registry_party_id", P1);
		});
		assertThat(customerAddresses(P1)).containsExactly("POSTAL_ADDRESS:Post 1");
		assertThat(contacts(P1)).singleElement().satisfies(row -> assertThat(channels(row.get("id"))).containsExactly("EMAIL:anna@x.se"));
		assertThat(registryPerson(P1)).satisfies(row -> {
			assertThat(row)
				.containsEntry("protection", "UNKNOWN")
				.containsEntry("checked", null);
		});
		assertThat(output).contains("Citizen did not answer in a message from CASE_DATA. Customers concerned: 1, contact persons concerned: 0").doesNotContain(P1);
	}

	@Test
	void anAnswerRecalculatesEveryCustomerOfThePersonAlsoInOtherMunicipalities() {
		insertRegistryPerson(P1, UNKNOWN);
		final var otherId = insertCustomer(OTHER_MUNICIPALITY_ID, P1, "PRIVATE", UNKNOWN, P1);
		final var soleTraderId = insertCustomer(OTHER_MUNICIPALITY_ID, SOLE_TRADER, "ENTERPRISE", UNKNOWN, P1);
		citizenLevels.put(P1, SECRECY_MARKING);

		final var messageId = handle(update(1, privateParty(P1, "APPLICANT")));

		assertThat(customer(P1)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(outcomes(P1, messageId)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "ENGAGEMENT_CREATED", "PROTECTION_CHANGED");
		assertThat(customer(OTHER_MUNICIPALITY_ID, P1)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(customer(OTHER_MUNICIPALITY_ID, SOLE_TRADER)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(logRows(OTHER_MUNICIPALITY_ID, P1)).singleElement().satisfies(row -> {
			assertThat(row)
				.containsEntry("outcome", "PROTECTION_CHANGED")
				.containsEntry("protection_level", "SECRECY_MARKING")
				.containsEntry("channel", "MESSAGE")
				.containsEntry("message_id", messageId)
				.containsEntry("request_id", REQUEST_ID)
				.containsEntry("source", null)
				.containsEntry("object_type", null)
				.containsEntry("object_id", null)
				.containsEntry("operation", null)
				.containsEntry("source_version", null)
				.containsEntry("performed_by", null);
		});
		assertThat(logRows(OTHER_MUNICIPALITY_ID, SOLE_TRADER)).singleElement().satisfies(row -> assertThat(row).containsEntry("outcome", "PROTECTION_CHANGED"));
		assertThat(marks()).containsKeys(customerId(P1), otherId, soleTraderId);
	}

	@Test
	void contactRowsAreNotUpdatedWhenThePersonsLevelChanges() {
		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P3, "CONTACT").withName("Anna")));
		final var before = contacts(P1);
		assertThat(registryPerson(P3)).containsEntry("protection", "UNKNOWN");

		citizenLevels.put(P3, SECRECY_MARKING);
		handle(update(1, privateParty(P3, "APPLICANT")).withObjectId(OTHER_OBJECT_ID));

		assertThat(registryPerson(P3)).containsEntry("protection", "SECRECY_MARKING");
		assertThat(customer(P3)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(contacts(P1)).isEqualTo(before);
		assertThat(customer(P1)).containsEntry("protection_level", "UNKNOWN");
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
			assertThat(row)
				.containsEntry("protection", "SECRECY_MARKING")
				.containsEntry("classified", "J")
				.containsEntry("protected_nr", "J");
		});
		assertThat(customer(P1)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(outcomes(P1)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "ENGAGEMENT_CREATED", "ENGAGEMENT_CREATED", "PROTECTION_CHANGED");
	}
}
