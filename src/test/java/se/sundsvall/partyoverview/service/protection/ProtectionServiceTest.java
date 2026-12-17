package se.sundsvall.partyoverview.service.protection;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.partyoverview.integration.db.CustomerAssertedProtectionRepository;
import se.sundsvall.partyoverview.integration.db.CustomerAssertedProtectionRepository.AssertedProtection;
import se.sundsvall.partyoverview.integration.db.EngagementRepository;
import se.sundsvall.partyoverview.integration.db.EngagementRepository.PartyProtection;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.integration.db.model.RegistryPersonEntity;
import se.sundsvall.partyoverview.service.model.RegistryAnswer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.PROTECTED_REGISTRATION;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;

@ExtendWith(MockitoExtension.class)
class ProtectionServiceTest {

	private static final String CUSTOMER_ID = "customer-id";
	private static final String PERSON = "8e2c9f0b-5a3d-4c11-9d0e-2f1b7a6c4d21";
	private static final OffsetDateTime CHECKED = OffsetDateTime.parse("2026-12-01T10:00:00Z");

	@Mock
	private RegistryPersonRepository registryPersonRepository;

	@Mock
	private CustomerAssertedProtectionRepository customerAssertedProtectionRepository;

	@Mock
	private EngagementRepository engagementRepository;

	@InjectMocks
	private ProtectionService service;

	static Stream<Arguments> effectiveLevels() {
		return Stream.of(
			arguments(NONE, List.of(), NONE),
			arguments(NONE, List.of(SECRECY_MARKING), SECRECY_MARKING),
			arguments(UNKNOWN, List.of(), UNKNOWN),
			arguments(UNKNOWN, List.of(NONE), UNKNOWN),
			arguments(UNKNOWN, List.of(SECRECY_MARKING), SECRECY_MARKING),
			arguments(UNKNOWN, List.of(PROTECTED_REGISTRATION, SECRECY_MARKING), PROTECTED_REGISTRATION),
			arguments(PROTECTED_REGISTRATION, List.of(SECRECY_MARKING), PROTECTED_REGISTRATION));
	}

	@ParameterizedTest(name = "registry {0} and sources {1} give {2}")
	@MethodSource("effectiveLevels")
	void theHighestLevelApplies(final ProtectionLevel registryLevel, final List<ProtectionLevel> sourceLevels, final ProtectionLevel expected) {
		assertThat(ProtectionService.effectiveLevel(registryLevel, sourceLevels)).isEqualTo(expected);
	}

	@Test
	void recalculateTakesThePersonsRowAndTheSources() {
		final var customer = customer().withRegistryPartyId(PERSON).withProtectionLevel(NONE);
		when(registryPersonRepository.findByPartyId(PERSON)).thenReturn(Optional.of(RegistryPersonEntity.create().withProtection(NONE)));
		when(customerAssertedProtectionRepository.findProtectionsByCustomerId(CUSTOMER_ID)).thenReturn(List.of());
		when(engagementRepository.findDistinctPartyProtectionsByCustomerIdAndPartyProtectionNotNull(CUSTOMER_ID)).thenReturn(List.<PartyProtection>of(() -> SECRECY_MARKING));

		assertThat(service.recalculate(customer)).isTrue();
		assertThat(customer.getProtectionLevel()).isEqualTo(SECRECY_MARKING);
		assertThat(service.recalculate(customer)).isFalse();
	}

	@Test
	void aMissingPersonRowIsUnknown() {
		final var customer = customer().withRegistryPartyId(PERSON).withProtectionLevel(NONE);
		when(registryPersonRepository.findByPartyId(PERSON)).thenReturn(Optional.empty());

		assertThat(service.recalculate(customer)).isTrue();
		assertThat(customer.getProtectionLevel()).isEqualTo(UNKNOWN);
	}

	@Test
	void anUnknownOwnerIsUnknownWithoutReadingAnyPerson() {
		final var customer = customer().withRegistryPartyUnknown(true).withProtectionLevel(UNKNOWN);

		assertThat(service.recalculate(customer)).isFalse();
		verifyNoInteractions(registryPersonRepository);
	}

	@Test
	void aCompanyThatIsNoSoleTraderHasNoRegistryLevel() {
		final var customer = customer().withProtectionLevel(UNKNOWN);
		when(customerAssertedProtectionRepository.findProtectionsByCustomerId(CUSTOMER_ID)).thenReturn(List.<AssertedProtection>of(() -> NONE));

		assertThat(service.recalculate(customer)).isTrue();
		assertThat(customer.getProtectionLevel()).isEqualTo(NONE);
	}

	@Test
	void aMissingRowIsCreatedWithTheAnswer() {
		when(registryPersonRepository.findForUpdateByPartyId(PERSON)).thenReturn(Optional.empty());

		assertThat(service.writePerson(PERSON, "2281", new RegistryAnswer(SECRECY_MARKING, "J", null, CHECKED))).isTrue();

		final var captor = ArgumentCaptor.forClass(RegistryPersonEntity.class);
		verify(registryPersonRepository).saveAndFlush(captor.capture());
		assertThat(captor.getValue()).satisfies(person -> {
			assertThat(person.getPartyId()).isEqualTo(PERSON);
			assertThat(person.getMunicipalityId()).isEqualTo("2281");
			assertThat(person.getProtection()).isEqualTo(SECRECY_MARKING);
			assertThat(person.getClassified()).isEqualTo("J");
			assertThat(person.getProtectedNr()).isNull();
			assertThat(person.getChecked()).isEqualTo(CHECKED);
		});
	}

	@Test
	void aMissingRowWithoutAnswerIsCreatedUnknownAndUnchecked() {
		when(registryPersonRepository.findForUpdateByPartyId(PERSON)).thenReturn(Optional.empty());

		assertThat(service.writePerson(PERSON, "2281", null)).isTrue();

		final var captor = ArgumentCaptor.forClass(RegistryPersonEntity.class);
		verify(registryPersonRepository).saveAndFlush(captor.capture());
		assertThat(captor.getValue().getProtection()).isEqualTo(UNKNOWN);
		assertThat(captor.getValue().getChecked()).isNull();
	}

	@Test
	void anOlderAnswerChangesNothing() {
		final var person = RegistryPersonEntity.create().withPartyId(PERSON).withProtection(NONE).withChecked(CHECKED);
		when(registryPersonRepository.findForUpdateByPartyId(PERSON)).thenReturn(Optional.of(person));

		assertThat(service.writePerson(PERSON, "2281", new RegistryAnswer(PROTECTED_REGISTRATION, null, "J", CHECKED.minusSeconds(1)))).isFalse();
		assertThat(service.writePerson(PERSON, "2281", new RegistryAnswer(PROTECTED_REGISTRATION, null, "J", CHECKED))).isFalse();
		assertThat(service.writePerson(PERSON, "2281", null)).isFalse();

		assertThat(person.getProtection()).isEqualTo(NONE);
		assertThat(person.getProtectedNr()).isNull();
		assertThat(person.getChecked()).isEqualTo(CHECKED);
		verify(registryPersonRepository, never()).saveAndFlush(any());
	}

	/**
	 * The stored time has the column's precision, microseconds. The clock can give more, as the JVM does on Windows, and
	 * two calls can start at the same time on a clock that only moves once per millisecond.
	 */
	@Test
	void anAnswerFromACallThatStartedAtTheSameTimeChangesNothing() {
		final var person = RegistryPersonEntity.create().withPartyId(PERSON).withProtection(NONE).withChecked(CHECKED);
		when(registryPersonRepository.findForUpdateByPartyId(PERSON)).thenReturn(Optional.of(person));

		assertThat(service.writePerson(PERSON, "2281", new RegistryAnswer(PROTECTED_REGISTRATION, null, "J", CHECKED.plusNanos(500)))).isFalse();

		assertThat(person.getProtection()).isEqualTo(NONE);
		assertThat(person.getChecked()).isEqualTo(CHECKED);
	}

	@Test
	void aNewerAnswerIsWritten() {
		final var person = RegistryPersonEntity.create().withPartyId(PERSON).withProtection(UNKNOWN);
		when(registryPersonRepository.findForUpdateByPartyId(PERSON)).thenReturn(Optional.of(person));

		assertThat(service.writePerson(PERSON, "2281", new RegistryAnswer(PROTECTED_REGISTRATION, null, "J", CHECKED))).isTrue();
		assertThat(person.getProtection()).isEqualTo(PROTECTED_REGISTRATION);
		assertThat(person.getProtectedNr()).isEqualTo("J");
		assertThat(person.getChecked()).isEqualTo(CHECKED);

		assertThat(service.writePerson(PERSON, "2281", new RegistryAnswer(PROTECTED_REGISTRATION, null, "J", CHECKED.plusSeconds(1)))).isTrue();
		assertThat(person.getChecked()).isEqualTo(CHECKED.plusSeconds(1));
		service.writePerson(PERSON, "2281", new RegistryAnswer(PROTECTED_REGISTRATION, "J", "J", CHECKED.plusSeconds(2)));
		assertThat(person.getClassified()).isEqualTo("J");
		service.writePerson(PERSON, "2281", new RegistryAnswer(PROTECTED_REGISTRATION, "J", "N", CHECKED.plusSeconds(3)));
		assertThat(person.getProtectedNr()).isEqualTo("N");
		assertThat(person.getChecked()).isEqualTo(CHECKED.plusSeconds(3));
	}

	@Test
	void aFlagLongerThanItsColumnIsShortened() {
		when(registryPersonRepository.findForUpdateByPartyId(PERSON)).thenReturn(Optional.empty());

		service.writePerson(PERSON, "2281", new RegistryAnswer(SECRECY_MARKING, "J".repeat(40), "N".repeat(33), CHECKED));

		final var captor = ArgumentCaptor.forClass(RegistryPersonEntity.class);
		verify(registryPersonRepository).saveAndFlush(captor.capture());
		assertThat(captor.getValue().getClassified()).isEqualTo("J".repeat(32));
		assertThat(captor.getValue().getProtectedNr()).isEqualTo("N".repeat(32));
	}

	private static CustomerEntity customer() {
		return CustomerEntity.create().withId(CUSTOMER_ID);
	}
}
