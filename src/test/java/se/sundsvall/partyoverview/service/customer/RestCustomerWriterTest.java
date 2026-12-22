package se.sundsvall.partyoverview.service.customer;

import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.OutputCaptureExtension;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.integration.citizen.model.Citizen;
import se.sundsvall.partyoverview.integration.db.CustomerAddressRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository.CustomerKey;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.CustomerAddressEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.service.enterprise.EnterpriseProfileService;
import se.sundsvall.partyoverview.service.model.ContactProtection;
import se.sundsvall.partyoverview.service.model.FetchedProfile;
import se.sundsvall.partyoverview.service.model.LogContext;
import se.sundsvall.partyoverview.service.model.NewCustomer;
import se.sundsvall.partyoverview.service.model.OfficerContact;
import se.sundsvall.partyoverview.service.model.PreparedCustomer;
import se.sundsvall.partyoverview.service.model.RegistryAnswer;
import se.sundsvall.partyoverview.service.model.ResolvedParty.EnterpriseParty;
import se.sundsvall.partyoverview.service.model.ResolvedParty.PrivateParty;
import se.sundsvall.partyoverview.service.technicallog.TechnicalLogWriter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POPULATION_REGISTRATION_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CUSTOMER_CREATED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.PROTECTION_CHANGED;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.ENTERPRISE;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;
import static se.sundsvall.partyoverview.integration.legalentity.LegalEntityFixtures.SCA_PARTY_ID;
import static se.sundsvall.partyoverview.integration.legalentity.LegalEntityFixtures.scaLegalEntity;

@ExtendWith({
	MockitoExtension.class, OutputCaptureExtension.class
})
class RestCustomerWriterTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = "8a6a3ef6-e0b0-4e46-b4c0-3a5b1f7c6a10";
	private static final String OWNER_PARTY_ID = "0b6a3ef6-e0b0-4e46-b4c0-3a5b1f7c6a10";
	private static final String OFFICER_PARTY_ID = "1c6a3ef6-e0b0-4e46-b4c0-3a5b1f7c6a10";
	private static final String SOLE_TRADER_PARTY_ID = "ff6a3ef6-e0b0-4e46-b4c0-3a5b1f7c6a10";
	private static final LogContext CONTEXT = LogContext.rest("request-id", "joe01doe");
	private static final OffsetDateTime CHECKED = OffsetDateTime.parse("2026-12-01T10:00:00+01:00");

	@Mock
	private CustomerRepository customerRepository;

	@Mock
	private CustomerAddressRepository customerAddressRepository;

	@Mock
	private ProtectionService protectionService;

	@Mock
	private EnterpriseProfileService enterpriseProfileService;

	@Mock
	private TechnicalLogWriter technicalLogWriter;

	@Mock
	private EntityManager entityManager;

	private RestCustomerWriter writer() {
		return new RestCustomerWriter(customerRepository, new CustomerLocker(customerRepository), new CustomerCreator(customerRepository, technicalLogWriter),
			new RegistryNameAddressWriter(customerAddressRepository), protectionService, enterpriseProfileService, technicalLogWriter, entityManager);
	}

	@Test
	void lockOrCreateCreatesAPersonWithCitizensDataAndLocksTheOtherCustomersInPartyIdOrder() {
		final var citizen = citizen(SECRECY_MARKING);
		final var prepared = new PreparedCustomer(MUNICIPALITY_ID, PARTY_ID, PRIVATE, new PrivateParty(citizen), new NewCustomer(PARTY_ID, false, null),
			Map.of(PARTY_ID, RegistryAnswer.of(citizen, CHECKED)));
		final var soleTrader = customer(SOLE_TRADER_PARTY_ID).withProtectionLevel(NONE);
		final var otherMunicipality = customer(PARTY_ID).withMunicipalityId("2260").withProtectionLevel(NONE);
		when(customerRepository.findKeysByRegistryPartyIdIn(Set.of(PARTY_ID))).thenReturn(List.of(key("2260", PARTY_ID), key(MUNICIPALITY_ID, SOLE_TRADER_PARTY_ID)));
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId(any(), any())).thenAnswer(invocation -> switch (invocation.<String>getArgument(0)
			+ invocation.<String>getArgument(1))
		{
			case "2260" + PARTY_ID -> Optional.of(otherMunicipality);
			case MUNICIPALITY_ID + SOLE_TRADER_PARTY_ID -> Optional.of(soleTrader);
			default -> Optional.empty();
		});
		when(protectionService.recalculate(any())).thenAnswer(invocation -> {
			final var customer = invocation.<CustomerEntity>getArgument(0);
			final var changed = customer != otherMunicipality;
			customer.setProtectionLevel(SECRECY_MARKING);
			return changed;
		});

		final var customer = writer().lockOrCreate(prepared, CONTEXT);

		assertThat(customer.getPartyType()).isEqualTo(PRIVATE);
		assertThat(customer.getRegistryPartyId()).isEqualTo(PARTY_ID);
		assertThat(customer.isRegistryPartyUnknown()).isFalse();
		assertThat(customer.getName()).isEqualTo("N".repeat(255));
		assertThat(customer.getNameAddressSourceModified()).isNotNull();
		@SuppressWarnings("unchecked")
		final ArgumentCaptor<List<CustomerAddressEntity>> addresses = ArgumentCaptor.forClass(List.class);
		final var order = inOrder(customerRepository, customerAddressRepository, protectionService, technicalLogWriter, entityManager);
		order.verify(customerRepository).findForUpdateByMunicipalityIdAndPartyId("2260", PARTY_ID);
		order.verify(customerRepository).findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID);
		order.verify(customerRepository).saveAndFlush(customer);
		order.verify(technicalLogWriter).log(CONTEXT, customer, CUSTOMER_CREATED);
		order.verify(customerAddressRepository).saveAll(addresses.capture());
		order.verify(customerRepository).findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, SOLE_TRADER_PARTY_ID);
		order.verify(protectionService).writePerson(PARTY_ID, MUNICIPALITY_ID, RegistryAnswer.of(citizen, CHECKED));
		order.verify(entityManager).flush();
		order.verify(technicalLogWriter).log(CONTEXT, customer, PROTECTION_CHANGED);
		order.verify(technicalLogWriter).log(CONTEXT.withoutObject(), soleTrader, PROTECTION_CHANGED);
		assertThat(addresses.getValue()).singleElement().satisfies(address -> assertThat(address.getAddress().getStreet()).hasSize(255));
		verify(technicalLogWriter, never()).log(any(), eq(otherMunicipality), any());
		verifyNoInteractions(enterpriseProfileService);
	}

	@Test
	void lockOrCreateLogsNoFirstLevelThatIsNone() {
		final var citizen = citizen(NONE);
		final var prepared = new PreparedCustomer(MUNICIPALITY_ID, PARTY_ID, PRIVATE, new PrivateParty(citizen), new NewCustomer(PARTY_ID, false, null),
			Map.of(PARTY_ID, RegistryAnswer.of(citizen, CHECKED)));
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.empty());
		when(protectionService.recalculate(any())).thenAnswer(invocation -> {
			invocation.<CustomerEntity>getArgument(0).setProtectionLevel(NONE);
			return true;
		});

		final var customer = writer().lockOrCreate(prepared, CONTEXT);

		verify(technicalLogWriter).log(CONTEXT, customer, CUSTOMER_CREATED);
		verify(technicalLogWriter, never()).log(CONTEXT, customer, PROTECTION_CHANGED);
	}

	/**
	 * Without a time for the name and address, a later message whose change is older than the note still gives the customer
	 * its name.
	 */
	@Test
	void lockOrCreateSetsNoTimeForTheNameAndAddressWhenCitizenHasNeither() {
		final var citizen = new Citizen(PARTY_ID, NONE, null, null, null, List.of());
		final var prepared = new PreparedCustomer(MUNICIPALITY_ID, PARTY_ID, PRIVATE, new PrivateParty(citizen), new NewCustomer(PARTY_ID, false, null),
			Map.of(PARTY_ID, RegistryAnswer.of(citizen, CHECKED)));

		final var customer = writer().lockOrCreate(prepared, CONTEXT);

		assertThat(customer.getName()).isNull();
		assertThat(customer.getNameAddressSourceModified()).isNull();
		verifyNoInteractions(customerAddressRepository);
	}

	@Test
	void lockOrCreateKeepsTheDataOfACustomerThatAMessageCreatedMeanwhile() {
		final var citizen = citizen(SECRECY_MARKING);
		final var prepared = new PreparedCustomer(MUNICIPALITY_ID, PARTY_ID, PRIVATE, new PrivateParty(citizen), new NewCustomer(PARTY_ID, false, null),
			Map.of(PARTY_ID, RegistryAnswer.of(citizen, CHECKED)));
		final var existing = customer(PARTY_ID).withName("Från källan").withProtectionLevel(NONE);
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(existing));
		when(protectionService.recalculate(existing)).thenReturn(true);

		assertThat(writer().lockOrCreate(prepared, CONTEXT)).isSameAs(existing);

		assertThat(existing.getName()).isEqualTo("Från källan");
		verify(protectionService).writePerson(PARTY_ID, MUNICIPALITY_ID, RegistryAnswer.of(citizen, CHECKED));
		verify(technicalLogWriter).log(CONTEXT, existing, PROTECTION_CHANGED);
		verify(customerRepository, never()).saveAndFlush(any());
		verifyNoInteractions(customerAddressRepository);
	}

	@Test
	void lockOrCreateCreatesACompanyWithItsProfileAndOfficers() {
		final var legalEntity = scaLegalEntity();
		final var profile = new FetchedProfile(legalEntity.profile(), List.of(
			new OfficerContact("Anna", "VD", OFFICER_PARTY_ID, ContactProtection.registry(OFFICER_PARTY_ID))), CHECKED);
		final var prepared = new PreparedCustomer(MUNICIPALITY_ID, SCA_PARTY_ID, ENTERPRISE, new EnterpriseParty(legalEntity),
			new NewCustomer(null, false, profile), Map.of());
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, SCA_PARTY_ID)).thenReturn(Optional.empty());

		final var customer = writer().lockOrCreate(prepared, CONTEXT);

		assertThat(customer.getPartyType()).isEqualTo(ENTERPRISE);
		assertThat(customer.getRegistryPartyId()).isNull();
		assertThat(customer.isRegistryPartyUnknown()).isFalse();
		assertThat(customer.getName()).isEqualTo(legalEntity.name());
		verify(protectionService).writePerson(OFFICER_PARTY_ID, MUNICIPALITY_ID, null);
		verify(enterpriseProfileService).write(customer, profile);
		verify(protectionService).recalculate(customer);
		verify(customerRepository, never()).findKeysByRegistryPartyIdIn(anyCollection());
	}

	@Test
	void lockOrCreateCreatesACustomerThatWasDeletedMeanwhileWithoutAnswers() {
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId(any(), any())).thenReturn(Optional.empty());

		final var person = writer().lockOrCreate(PreparedCustomer.existing(MUNICIPALITY_ID, PARTY_ID, PRIVATE), CONTEXT);
		final var company = writer().lockOrCreate(PreparedCustomer.existing(MUNICIPALITY_ID, SCA_PARTY_ID, ENTERPRISE), CONTEXT);

		assertThat(person.getRegistryPartyId()).isEqualTo(PARTY_ID);
		assertThat(person.getName()).isNull();
		assertThat(person.getNameAddressSourceModified()).isNull();
		assertThat(company.getRegistryPartyId()).isNull();
		assertThat(company.isRegistryPartyUnknown()).isTrue();
		verify(protectionService).writePerson(PARTY_ID, MUNICIPALITY_ID, null);
		verify(technicalLogWriter).log(CONTEXT, person, CUSTOMER_CREATED);
		verify(technicalLogWriter).log(CONTEXT, company, CUSTOMER_CREATED);
		verifyNoInteractions(customerAddressRepository, enterpriseProfileService);
	}

	@Test
	void lockOrCreateOnlyLocksAnExistingCustomerWithoutAnswers() {
		final var existing = customer(PARTY_ID);
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(existing));

		assertThat(writer().lockOrCreate(PreparedCustomer.existing(MUNICIPALITY_ID, PARTY_ID, PRIVATE), CONTEXT)).isSameAs(existing);

		verifyNoInteractions(protectionService, technicalLogWriter, customerAddressRepository, enterpriseProfileService);
	}

	@Test
	void lockGives404ForAMissingCustomer() {
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.empty());
		final var writer = writer();

		assertThatThrownBy(() -> writer.lock(MUNICIPALITY_ID, PARTY_ID))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(NOT_FOUND));
		verify(customerRepository, never()).saveAndFlush(any());
	}

	private static Citizen citizen(final ProtectionLevel level) {
		return new Citizen(PARTY_ID, level, "N", "J", " " + "N".repeat(300) + " ", List.of(AddressEmbeddable.create()
			.withAddressType(POPULATION_REGISTRATION_ADDRESS)
			.withStreet("S".repeat(300))
			.withCity("SUNDSVALL")));
	}

	private static CustomerEntity customer(final String partyId) {
		return CustomerEntity.create().withId("id-" + partyId).withMunicipalityId(MUNICIPALITY_ID).withPartyId(partyId).withPartyType(PRIVATE)
			.withProtectionLevel(UNKNOWN);
	}

	private static CustomerKey key(final String municipalityId, final String partyId) {
		return new CustomerKey() {

			@Override
			public String getMunicipalityId() {
				return municipalityId;
			}

			@Override
			public String getPartyId() {
				return partyId;
			}
		};
	}
}
