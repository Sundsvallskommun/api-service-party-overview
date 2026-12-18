package se.sundsvall.partyoverview.service.message;

import generated.se.sundsvall.partyoverview.ObjectType;
import generated.se.sundsvall.partyoverview.PartyType;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.partyoverview.integration.IntegrationOutageException;
import se.sundsvall.partyoverview.integration.citizen.CitizenIntegration;
import se.sundsvall.partyoverview.integration.citizen.model.Citizen;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.DeadlockRetry;
import se.sundsvall.partyoverview.integration.db.PartyRoleRepository;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.PartyRoleEntity;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.integration.db.model.RoleClassification;
import se.sundsvall.partyoverview.integration.legalentity.LegalEntityIntegration;
import se.sundsvall.partyoverview.integration.legalentity.model.Officer;
import se.sundsvall.partyoverview.service.PartyLookup;
import se.sundsvall.partyoverview.service.model.ContactProtection;
import se.sundsvall.partyoverview.service.model.NewCustomer;
import se.sundsvall.partyoverview.service.model.OfficerContact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.junit.jupiter.params.provider.EnumSource.Mode.EXCLUDE;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.COMPANY;
import static se.sundsvall.partyoverview.service.message.MessageTestData.MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.ORGANIZATION_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_ORGANIZATION_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OWNER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P1;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P2;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P3;
import static se.sundsvall.partyoverview.service.message.MessageTestData.PERSONAL_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.PROFILE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOLE_TRADER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOLE_TRADER_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOURCE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.UNKNOWN_PERSONAL_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.customerDelete;
import static se.sundsvall.partyoverview.service.message.MessageTestData.customerUpdate;
import static se.sundsvall.partyoverview.service.message.MessageTestData.delete;
import static se.sundsvall.partyoverview.service.message.MessageTestData.enterpriseParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.legalEntity;
import static se.sundsvall.partyoverview.service.message.MessageTestData.legalIdParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.partyWithoutId;
import static se.sundsvall.partyoverview.service.message.MessageTestData.privateParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.update;

@ExtendWith({
	MockitoExtension.class, OutputCaptureExtension.class
})
@MockitoSettings(strictness = Strictness.LENIENT)
class MessageServiceTest {

	private static final String MESSAGE_ID = "6b8e4c1a-0000-4000-8000-000000000001";

	@Mock
	private PartyRoleRepository partyRoleRepository;

	@Mock
	private CustomerRepository customerRepository;

	@Mock
	private RegistryPersonRepository registryPersonRepository;

	@Mock
	private CitizenIntegration citizenIntegration;

	@Mock
	private LegalEntityIntegration legalEntityIntegration;

	@Mock
	private DeadlockRetry deadlockRetry;

	@Mock
	private MessageWriter messageWriter;

	private MessageService service;

	@BeforeEach
	void setup() {
		service = new MessageService(partyRoleRepository, customerRepository, citizenIntegration, legalEntityIntegration,
			new PartyLookup(citizenIntegration, legalEntityIntegration, registryPersonRepository), deadlockRetry, messageWriter);
		when(deadlockRetry.execute(any())).thenAnswer(invocation -> ((Supplier<?>) invocation.getArgument(0)).get());
		when(partyRoleRepository.findByMunicipalityIdAndSource(MUNICIPALITY_ID, SOURCE)).thenReturn(List.of(
			role("APPLICANT", RoleClassification.CUSTOMER),
			role("CONTACT", RoleClassification.CONTACT_PERSON),
			role("OBSERVER", RoleClassification.IGNORED)));
		when(citizenIntegration.getCitizens(anyString(), anyCollection())).thenAnswer(invocation -> citizens(invocation.getArgument(1), NONE));
	}

	@ParameterizedTest
	@EnumSource(names = {
		"ERRAND", "ASSET", "CONTRACT"
	})
	void anObjectWithEngagementsIsWritten(final ObjectType objectType) {
		service.handle(SOURCE, MESSAGE_ID, update(1, privateParty(P1, "APPLICANT")).withObjectType(objectType));

		assertThat(prepared().change().objectType()).hasToString(objectType.value());
	}

	@ParameterizedTest
	@EnumSource(mode = EXCLUDE, names = {
		"ERRAND", "ASSET", "CONTRACT", "CUSTOMER"
	})
	void anotherObjectTypeIsRejected(final ObjectType objectType) {
		final var message = update(1).withObjectType(objectType);

		assertThatIllegalArgumentException().isThrownBy(() -> service.handle(SOURCE, MESSAGE_ID, message)).withMessageContaining(objectType.value());
		verifyNoInteractions(messageWriter);
	}

	@Test
	void aDeleteIsWrittenWithoutLookups() {
		service.handle(SOURCE, MESSAGE_ID, delete(4));

		final var prepared = prepared();
		assertThat(prepared.change().version()).isEqualTo(4);
		assertThat(prepared.customers()).isEmpty();
		verifyNoInteractions(partyRoleRepository, citizenIntegration, legalEntityIntegration);
	}

	@Test
	void legalIdsAreMappedPerPartyType(final CapturedOutput output) {
		when(citizenIntegration.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_NUMBER))).thenReturn(Map.of(PERSONAL_NUMBER, P1));
		when(legalEntityIntegration.getPartyId(MUNICIPALITY_ID, PERSONAL_NUMBER)).thenReturn(Optional.of(COMPANY));
		when(legalEntityIntegration.getPartyId(MUNICIPALITY_ID, ORGANIZATION_NUMBER)).thenReturn(Optional.empty());
		when(customerRepository.findByMunicipalityIdAndPartyIdIn(eq(MUNICIPALITY_ID), anyCollection())).thenReturn(List.of(customer(P1), customer(COMPANY)));

		service.handle(SOURCE, MESSAGE_ID, update(1,
			legalIdParty(PartyType.PRIVATE, PERSONAL_NUMBER, "APPLICANT"),
			legalIdParty(PartyType.ENTERPRISE, PERSONAL_NUMBER, "APPLICANT"),
			legalIdParty(PartyType.ENTERPRISE, ORGANIZATION_NUMBER, "APPLICANT"),
			legalIdParty(PartyType.PRIVATE, "199001012386", "OBSERVER")));

		assertThat(prepared().customers()).extracting(customer -> customer.party().partyId()).containsExactly(P1, COMPANY);
		verify(citizenIntegration).getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_NUMBER));
		assertThat(output).contains("A party of the object errand-1 from CASE_DATA is skipped").doesNotContain(ORGANIZATION_NUMBER, PERSONAL_NUMBER, P1);
	}

	@Test
	void aFailureToMapALegalIdIsThrown() {
		when(citizenIntegration.getPartyIds(anyString(), anyCollection())).thenThrow(new IntegrationOutageException("Citizen did not answer"));
		final var message = update(1, legalIdParty(PartyType.PRIVATE, PERSONAL_NUMBER, "APPLICANT"));

		assertThatExceptionOfType(IntegrationOutageException.class).isThrownBy(() -> service.handle(SOURCE, MESSAGE_ID, message));
		verifyNoInteractions(messageWriter);
	}

	@Test
	void missingRolesAreSavedTrimmedAndWarned(final CapturedOutput output) {
		when(partyRoleRepository.existsByKey(MUNICIPALITY_ID, SOURCE, "MY_NS", "Helper")).thenReturn(false);
		when(partyRoleRepository.existsByKey(MUNICIPALITY_ID, SOURCE, "MY_NS", "")).thenReturn(true);

		service.handle(SOURCE, MESSAGE_ID, update(1, privateParty(P1, " Helper ", "APPLICANT"), privateParty(P2, "HELPER"), partyWithoutId()));

		final var captor = ArgumentCaptor.forClass(PartyRoleEntity.class);
		verify(partyRoleRepository).saveAndFlush(captor.capture());
		assertThat(captor.getValue()).satisfies(row -> {
			assertThat(row.getMunicipalityId()).isEqualTo(MUNICIPALITY_ID);
			assertThat(row.getSource()).isEqualTo(SOURCE);
			assertThat(row.getNamespace()).isEqualTo("MY_NS");
			assertThat(row.getRole()).isEqualTo("Helper");
			assertThat(row.getClassification()).isEqualTo(RoleClassification.UNCLASSIFIED);
			assertThat(row.getCreatedBy()).isNull();
		});
		assertThat(output).contains("CASE_DATA has no classification of the role 'Helper'").doesNotContain(P1, P2);
		assertThat(prepared().retainablePartyIds()).containsExactly(P2);
	}

	/**
	 * The object id and the role codes are the producer's text, and a line break would forge a log line.
	 */
	@Test
	void logsTheObjectIdAndTheRoleOnOneLine(final CapturedOutput output) {
		when(legalEntityIntegration.getPartyId(MUNICIPALITY_ID, ORGANIZATION_NUMBER)).thenReturn(Optional.empty());

		service.handle(SOURCE, MESSAGE_ID, update(1, legalIdParty(PartyType.ENTERPRISE, ORGANIZATION_NUMBER, "Help\r\nFORGED ROLE"))
			.withObjectId("errand\r\nFORGED OBJECT"));

		assertThat(output.getOut().lines().filter(line -> line.contains("FORGED ROLE")))
			.singleElement().asString().contains("has no classification of the role");
		assertThat(output.getOut().lines().filter(line -> line.contains("FORGED OBJECT")))
			.singleElement().asString().contains("A party of the object errand");
	}

	@Test
	void anExistingCustomerIsNotLookedUp() {
		when(customerRepository.findByMunicipalityIdAndPartyIdIn(eq(MUNICIPALITY_ID), anyCollection())).thenReturn(List.of(customer(COMPANY)));

		service.handle(SOURCE, MESSAGE_ID, update(1, enterpriseParty(COMPANY, "APPLICANT")));

		assertThat(prepared().customers()).singleElement().satisfies(customer -> assertThat(customer.newCustomer()).isNull());
		verifyNoInteractions(legalEntityIntegration);
		verify(citizenIntegration, never()).getCitizens(anyString(), anyCollection());
	}

	@Test
	void unauthorizedFromCitizenOnTheProtectionIsThrown() {
		when(citizenIntegration.getCitizens(anyString(), anyCollection())).thenThrow(new ClientProblem(UNAUTHORIZED, "401"));
		final var message = update(1, privateParty(P1, "APPLICANT"));

		assertThatExceptionOfType(ClientProblem.class).isThrownBy(() -> service.handle(SOURCE, MESSAGE_ID, message));
		verifyNoInteractions(messageWriter);
	}

	@Test
	void aNewCompanyGetsItsProfileAndOfficers(final CapturedOutput output) {
		when(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, COMPANY)).thenReturn(Optional.of(legalEntity(COMPANY, ORGANIZATION_NUMBER)));
		when(legalEntityIntegration.getOfficers(MUNICIPALITY_ID, ORGANIZATION_NUMBER)).thenReturn(List.of(
			new Officer("Anna", "Ledamot", SOLE_TRADER_NUMBER, "Personnummer"),
			new Officer("Revisorn AB", "Revisor", OTHER_ORGANIZATION_NUMBER, "ORGANISATIONSNUMMER"),
			new Officer("Bertil", "Suppleant", UNKNOWN_PERSONAL_NUMBER, "PERSONNUMMER"),
			new Officer("Cecilia", "Ledamot", "X", "PASS"),
			new Officer("David", "Ledamot", null, "PERSONNUMMER")));
		when(citizenIntegration.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_NUMBER, UNKNOWN_PERSONAL_NUMBER))).thenReturn(Map.of(PERSONAL_NUMBER, P1));
		when(legalEntityIntegration.getPartyId(MUNICIPALITY_ID, OTHER_ORGANIZATION_NUMBER)).thenReturn(Optional.of(OWNER));

		service.handle(SOURCE, MESSAGE_ID, update(1, enterpriseParty(COMPANY, "APPLICANT")));

		final var newCustomer = prepared().customers().getFirst().newCustomer();
		assertThat(newCustomer.registryPartyId()).isNull();
		assertThat(newCustomer.registryPartyUnknown()).isFalse();
		assertThat(newCustomer.profile().profile()).isEqualTo(PROFILE);
		assertThat(newCustomer.profile().fetched()).isNotNull();
		assertThat(newCustomer.profile().officers()).containsExactly(
			new OfficerContact("Anna", "Ledamot", P1, ContactProtection.registry(P1)),
			new OfficerContact("Revisorn AB", "Revisor", OWNER, ContactProtection.company()),
			new OfficerContact("Bertil", "Suppleant", null, ContactProtection.unverified()),
			new OfficerContact("Cecilia", "Ledamot", null, ContactProtection.unverified()),
			new OfficerContact("David", "Ledamot", null, ContactProtection.unverified()));
		verify(citizenIntegration).getCitizens(MUNICIPALITY_ID, List.of(P1));
		assertThat(output).doesNotContain("did not answer");
	}

	@Test
	void anOfficerThatIsASoleTraderGetsItsOwner() {
		when(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, COMPANY)).thenReturn(Optional.of(legalEntity(COMPANY, ORGANIZATION_NUMBER)));
		when(legalEntityIntegration.getOfficers(MUNICIPALITY_ID, ORGANIZATION_NUMBER))
			.thenReturn(List.of(new Officer("Firman", "Revisor", SOLE_TRADER_NUMBER, "Organisationsnummer")));
		when(legalEntityIntegration.getPartyId(MUNICIPALITY_ID, SOLE_TRADER_NUMBER)).thenReturn(Optional.of(P2));
		when(citizenIntegration.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_NUMBER))).thenReturn(Map.of(PERSONAL_NUMBER, OWNER));

		service.handle(SOURCE, MESSAGE_ID, update(1, enterpriseParty(COMPANY, "APPLICANT")));

		assertThat(prepared().customers().getFirst().newCustomer().profile().officers())
			.containsExactly(new OfficerContact("Firman", "Revisor", P2, ContactProtection.registry(OWNER)));
	}

	@ParameterizedTest
	@MethodSource("se.sundsvall.partyoverview.service.message.MessageTestData#noAnswers")
	void noAnswerForTheOfficersGivesNoProfile(final RuntimeException failure, final CapturedOutput output) {
		when(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, COMPANY)).thenReturn(Optional.of(legalEntity(COMPANY, ORGANIZATION_NUMBER)));
		when(legalEntityIntegration.getOfficers(MUNICIPALITY_ID, ORGANIZATION_NUMBER)).thenReturn(List.of(new Officer("Anna", "Ledamot", PERSONAL_NUMBER,
			"PERSONNUMMER")));
		when(citizenIntegration.getPartyIds(anyString(), anyCollection())).thenThrow(failure);

		service.handle(SOURCE, MESSAGE_ID, update(1, enterpriseParty(COMPANY, "APPLICANT")));

		final var newCustomer = prepared().customers().getFirst().newCustomer();
		assertThat(newCustomer.profile()).isNull();
		assertThat(newCustomer.registryPartyUnknown()).isFalse();
		assertThat(output).contains("Citizen did not answer in a message from CASE_DATA. Customers concerned: 1, contact persons concerned: 0")
			.doesNotContain("LegalEntity did not answer", COMPANY);
	}

	@ParameterizedTest
	@MethodSource("se.sundsvall.partyoverview.service.message.MessageTestData#noAnswers")
	void noAnswerForAnOfficersOrganizationNumberGivesNoProfile(final RuntimeException failure, final CapturedOutput output) {
		when(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, COMPANY)).thenReturn(Optional.of(legalEntity(COMPANY, ORGANIZATION_NUMBER)));
		when(legalEntityIntegration.getOfficers(MUNICIPALITY_ID, ORGANIZATION_NUMBER)).thenReturn(List.of(new Officer("Revisorn AB", "Revisor",
			OTHER_ORGANIZATION_NUMBER, "ORGANISATIONSNUMMER")));
		when(legalEntityIntegration.getPartyId(MUNICIPALITY_ID, OTHER_ORGANIZATION_NUMBER)).thenThrow(failure);

		service.handle(SOURCE, MESSAGE_ID, update(1, enterpriseParty(COMPANY, "APPLICANT")));

		final var newCustomer = prepared().customers().getFirst().newCustomer();
		assertThat(newCustomer.profile()).isNull();
		assertThat(newCustomer.registryPartyUnknown()).isFalse();
		assertThat(output).contains("LegalEntity did not answer in a message from CASE_DATA. Customers concerned: 1, contact persons concerned: 0")
			.doesNotContain("Citizen did not answer", COMPANY, OTHER_ORGANIZATION_NUMBER);
	}

	@ParameterizedTest
	@MethodSource("se.sundsvall.partyoverview.service.message.MessageTestData#noAnswers")
	void anOfficerWhoseOwnerCitizenDoesNotAnswerForIsUnverified(final RuntimeException failure, final CapturedOutput output) {
		when(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, COMPANY)).thenReturn(Optional.of(legalEntity(COMPANY, ORGANIZATION_NUMBER)));
		when(legalEntityIntegration.getOfficers(MUNICIPALITY_ID, ORGANIZATION_NUMBER))
			.thenReturn(List.of(new Officer("Firman", "Revisor", SOLE_TRADER_NUMBER, "ORGANISATIONSNUMMER")));
		when(legalEntityIntegration.getPartyId(MUNICIPALITY_ID, SOLE_TRADER_NUMBER)).thenReturn(Optional.of(P2));
		when(citizenIntegration.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_NUMBER))).thenThrow(failure);

		service.handle(SOURCE, MESSAGE_ID, update(1, enterpriseParty(COMPANY, "APPLICANT")));

		assertThat(prepared().customers().getFirst().newCustomer().profile().officers())
			.containsExactly(new OfficerContact("Firman", "Revisor", P2, ContactProtection.unverified()));
		assertThat(output).contains("Citizen did not answer in a message from CASE_DATA. Customers concerned: 0, contact persons concerned: 1")
			.doesNotContain("LegalEntity did not answer", P2);
	}

	@Test
	void anOfficerIsNotCountedWhenTheProfileIsNotWritten(final CapturedOutput output) {
		when(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, COMPANY)).thenReturn(Optional.of(legalEntity(COMPANY, ORGANIZATION_NUMBER)));
		when(legalEntityIntegration.getOfficers(MUNICIPALITY_ID, ORGANIZATION_NUMBER)).thenReturn(List.of(
			new Officer("Firman", "Revisor", SOLE_TRADER_NUMBER, "ORGANISATIONSNUMMER"),
			new Officer("Revisorn AB", "Revisor", OTHER_ORGANIZATION_NUMBER, "ORGANISATIONSNUMMER")));
		when(legalEntityIntegration.getPartyId(MUNICIPALITY_ID, SOLE_TRADER_NUMBER)).thenReturn(Optional.of(P2));
		when(citizenIntegration.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_NUMBER))).thenThrow(new IntegrationOutageException("no answer"));
		when(legalEntityIntegration.getPartyId(MUNICIPALITY_ID, OTHER_ORGANIZATION_NUMBER)).thenThrow(new IntegrationOutageException("no answer"));

		service.handle(SOURCE, MESSAGE_ID, update(1, enterpriseParty(COMPANY, "APPLICANT")));

		assertThat(prepared().customers().getFirst().newCustomer().profile()).isNull();
		assertThat(output).contains("LegalEntity did not answer in a message from CASE_DATA. Customers concerned: 1, contact persons concerned: 0")
			.doesNotContain("Citizen did not answer");
	}

	/**
	 * A new company that LegalEntity does not answer for, a sole trader whose owner Citizen does not answer for, and a
	 * customer, a contact person and an officer of another new company whose status Citizen does not answer for.
	 */
	@Test
	void noAnswerIsWarnedPerIntegrationWithTheSourceAndTheNumbersConcerned(final CapturedOutput output) {
		final var otherCompany = "3f2b1c4d-0000-4000-8000-0000000000c3";
		when(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, COMPANY)).thenThrow(new IntegrationOutageException("no answer"));
		when(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, SOLE_TRADER)).thenReturn(Optional.of(legalEntity(SOLE_TRADER, SOLE_TRADER_NUMBER)));
		when(citizenIntegration.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_NUMBER))).thenThrow(new IntegrationOutageException("no answer"));
		when(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, otherCompany)).thenReturn(Optional.of(legalEntity(otherCompany, ORGANIZATION_NUMBER)));
		when(legalEntityIntegration.getOfficers(MUNICIPALITY_ID, ORGANIZATION_NUMBER))
			.thenReturn(List.of(new Officer("Anna", "Ledamot", UNKNOWN_PERSONAL_NUMBER, "PERSONNUMMER")));
		when(citizenIntegration.getPartyIds(MUNICIPALITY_ID, List.of(UNKNOWN_PERSONAL_NUMBER))).thenReturn(Map.of(UNKNOWN_PERSONAL_NUMBER, P3));
		when(citizenIntegration.getCitizens(anyString(), anyCollection())).thenThrow(new IntegrationOutageException("no answer"));

		service.handle(SOURCE, MESSAGE_ID, update(1, enterpriseParty(COMPANY, "APPLICANT"), enterpriseParty(SOLE_TRADER, "APPLICANT"),
			enterpriseParty(otherCompany, "APPLICANT"), privateParty(P1, "APPLICANT"), privateParty(P2, "CONTACT")));

		assertThat(prepared().customers()).extracting(customer -> customer.newCustomer().registryPartyUnknown()).containsExactly(true, true, false, false);
		assertThat(output)
			.contains("LegalEntity did not answer in a message from CASE_DATA. Customers concerned: 1, contact persons concerned: 0")
			.contains("Citizen did not answer in a message from CASE_DATA. Customers concerned: 2, contact persons concerned: 2")
			.doesNotContain(COMPANY, SOLE_TRADER, otherCompany, P1, P2, P3);
	}

	@Test
	void aClientProblemForTheOfficersIsThrown() {
		when(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, COMPANY)).thenReturn(Optional.of(legalEntity(COMPANY, ORGANIZATION_NUMBER)));
		when(legalEntityIntegration.getOfficers(MUNICIPALITY_ID, ORGANIZATION_NUMBER)).thenThrow(new ClientProblem(FORBIDDEN, "403"));
		final var message = update(1, enterpriseParty(COMPANY, "APPLICANT"));

		assertThatExceptionOfType(ClientProblem.class).isThrownBy(() -> service.handle(SOURCE, MESSAGE_ID, message));
	}

	@Test
	void aCompanyContactThatIsACustomerIsNotLookedUp() {
		when(customerRepository.findByMunicipalityIdAndPartyIdIn(eq(MUNICIPALITY_ID), anyCollection())).thenReturn(List.of(
			customer(P1),
			customer(COMPANY),
			customer(P2).withRegistryPartyId(OWNER)));

		service.handle(SOURCE, MESSAGE_ID, update(1, privateParty(P1, "APPLICANT"), enterpriseParty(COMPANY, "CONTACT"), enterpriseParty(P2, "CONTACT")));

		assertThat(prepared().contactPersons()).extracting(PreparedMessage.ContactPerson::protection)
			.containsExactly(ContactProtection.company(), ContactProtection.registry(OWNER));
		verifyNoInteractions(legalEntityIntegration);
	}

	@Test
	void aCompanyContactWithAnUnknownOwnershipIsLookedUpAsANewCompany() {
		when(customerRepository.findByMunicipalityIdAndPartyIdIn(eq(MUNICIPALITY_ID), anyCollection()))
			.thenReturn(List.of(customer(P1), customer(COMPANY).withRegistryPartyUnknown(true)));
		when(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, COMPANY)).thenReturn(Optional.of(legalEntity(COMPANY, SOLE_TRADER_NUMBER)));
		when(citizenIntegration.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_NUMBER))).thenReturn(Map.of(PERSONAL_NUMBER, OWNER));

		service.handle(SOURCE, MESSAGE_ID, update(1, privateParty(P1, "APPLICANT"), enterpriseParty(COMPANY, "CONTACT")));

		assertThat(prepared().contactPersons()).singleElement().extracting(PreparedMessage.ContactPerson::protection).isEqualTo(ContactProtection.registry(OWNER));
	}

	@Test
	void aCompanyContactFromTheMessageIsCheckedByItsNumber() {
		when(legalEntityIntegration.getPartyId(MUNICIPALITY_ID, ORGANIZATION_NUMBER)).thenReturn(Optional.of(COMPANY));
		when(legalEntityIntegration.getPartyId(MUNICIPALITY_ID, SOLE_TRADER_NUMBER)).thenReturn(Optional.of(P2));
		when(citizenIntegration.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_NUMBER))).thenReturn(Map.of(PERSONAL_NUMBER, OWNER));

		service.handle(SOURCE, MESSAGE_ID, update(1, privateParty(P1, "APPLICANT"),
			legalIdParty(PartyType.ENTERPRISE, ORGANIZATION_NUMBER, "CONTACT"),
			legalIdParty(PartyType.ENTERPRISE, SOLE_TRADER_NUMBER, "CONTACT")));

		assertThat(prepared().contactPersons()).extracting(PreparedMessage.ContactPerson::protection)
			.containsExactly(ContactProtection.company(), ContactProtection.registry(OWNER));
		verify(legalEntityIntegration, never()).getLegalEntity(anyString(), anyString());
	}

	@Test
	void aCompanyContactWhoseOwnershipCannotBeToldIsUnverified(final CapturedOutput output) {
		when(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, COMPANY)).thenThrow(new IntegrationOutageException("no answer"));
		when(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, P2)).thenReturn(Optional.of(legalEntity(P2, SOLE_TRADER_NUMBER)));
		when(legalEntityIntegration.getLegalEntity(MUNICIPALITY_ID, OWNER)).thenReturn(Optional.of(legalEntity(OWNER, "1")));
		when(citizenIntegration.getPartyIds(anyString(), anyCollection())).thenReturn(Map.of());

		service.handle(SOURCE, MESSAGE_ID, update(1, privateParty(P1, "APPLICANT"), enterpriseParty(COMPANY, "CONTACT"), enterpriseParty(P2, "CONTACT"),
			enterpriseParty(OWNER, "CONTACT")));

		assertThat(prepared().contactPersons()).extracting(PreparedMessage.ContactPerson::protection)
			.containsExactly(ContactProtection.unverified(), ContactProtection.unverified(), ContactProtection.unverified());
		assertThat(output).contains("LegalEntity did not answer in a message from CASE_DATA. Customers concerned: 0, contact persons concerned: 1")
			.doesNotContain("Citizen did not answer", COMPANY);
	}

	@Test
	void aCustomerUpdateIsAboutItsPartyWhateverItsRoles() {
		service.handle(SOURCE, MESSAGE_ID, customerUpdate(1, privateParty(P1, "OBSERVER", "Helper", "CONTACT")));

		final var prepared = prepared();
		assertThat(prepared.customers()).singleElement().satisfies(customer -> {
			assertThat(customer.party().partyId()).isEqualTo(P1);
			assertThat(customer.newCustomer()).isEqualTo(new NewCustomer(P1, false, null));
		});
		assertThat(prepared.contactPersons()).isEmpty();
		assertThat(prepared.retainablePartyIds()).isEmpty();
		assertThat(prepared.registryAnswers()).containsOnlyKeys(P1);
		verifyNoInteractions(partyRoleRepository);
	}

	@Test
	void aCustomerDeleteMapsTheLegalIdAndLooksUpNothingElse() {
		when(citizenIntegration.getPartyIds(MUNICIPALITY_ID, List.of(PERSONAL_NUMBER))).thenReturn(Map.of(PERSONAL_NUMBER, P1));

		service.handle(SOURCE, MESSAGE_ID, customerDelete(1, legalIdParty(PartyType.PRIVATE, PERSONAL_NUMBER)));

		final var prepared = prepared();
		assertThat(prepared.customers()).singleElement().satisfies(customer -> {
			assertThat(customer.party().partyId()).isEqualTo(P1);
			assertThat(customer.newCustomer()).isNull();
		});
		assertThat(prepared.registryAnswers()).isEmpty();
		verify(citizenIntegration, never()).getCitizens(anyString(), anyCollection());
		verifyNoInteractions(partyRoleRepository, customerRepository, legalEntityIntegration);
	}

	@Test
	void aFailureToMapTheCustomersLegalIdIsThrown() {
		when(citizenIntegration.getPartyIds(anyString(), anyCollection())).thenThrow(new IntegrationOutageException("Citizen did not answer"));
		final var message = customerDelete(1, legalIdParty(PartyType.PRIVATE, PERSONAL_NUMBER));

		assertThatExceptionOfType(IntegrationOutageException.class).isThrownBy(() -> service.handle(SOURCE, MESSAGE_ID, message));
		verifyNoInteractions(messageWriter);
	}

	private PreparedMessage prepared() {
		final var captor = ArgumentCaptor.forClass(PreparedMessage.class);
		verify(messageWriter).apply(captor.capture());
		return captor.getValue();
	}

	private static Map<String, Citizen> citizens(final Collection<String> partyIds, final ProtectionLevel level) {
		final var citizens = new LinkedHashMap<String, Citizen>();
		partyIds.forEach(partyId -> citizens.put(partyId, new Citizen(partyId, level, null, null, null, List.of())));
		return citizens;
	}

	private static CustomerEntity customer(final String partyId) {
		return CustomerEntity.create().withId("id-" + partyId).withMunicipalityId(MUNICIPALITY_ID).withPartyId(partyId);
	}

	private static PartyRoleEntity role(final String role, final RoleClassification classification) {
		return PartyRoleEntity.create().withMunicipalityId(MUNICIPALITY_ID).withSource(SOURCE).withRole(role).withClassification(classification);
	}
}
