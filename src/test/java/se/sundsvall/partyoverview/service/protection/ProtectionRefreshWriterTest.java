package se.sundsvall.partyoverview.service.protection;

import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.partyoverview.integration.db.ContactRepository;
import se.sundsvall.partyoverview.integration.db.CustomerAddressRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository.CustomerKey;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.PersonKey;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.PersonReference;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.service.TechnicalLogService;
import se.sundsvall.partyoverview.service.enterprise.EnterpriseProfileService;
import se.sundsvall.partyoverview.service.model.LockKey;
import se.sundsvall.partyoverview.service.model.LogContext;
import se.sundsvall.partyoverview.service.model.RegistryAnswer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.ENTERPRISE;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;

@ExtendWith(MockitoExtension.class)
class ProtectionRefreshWriterTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PERSON = "1f0e6a62-4c9b-4c4b-9f25-5b7a3e2f0d01";
	private static final String OTHER_PERSON = "8a2c1b44-0d3e-4f5a-8b6c-7d8e9f0a1b02";
	private static final OffsetDateTime CALLED = OffsetDateTime.parse("2026-12-17T01:00:00.123456+01:00");
	private static final LogContext CONTEXT = LogContext.scheduler("the-request-id");

	@Mock
	private CustomerRepository customerRepository;

	@Mock
	private ContactRepository contactRepository;

	@Mock
	private RegistryPersonRepository registryPersonRepository;

	@Mock
	private CustomerAddressRepository customerAddressRepository;

	@Mock
	private ProtectionService protectionService;

	@Mock
	private EnterpriseProfileService enterpriseProfileService;

	@Mock
	private TechnicalLogService technicalLogService;

	@Mock
	private EntityManager entityManager;

	@InjectMocks
	private ProtectionRefreshWriter writer;

	/**
	 * The persons' rows are deleted after the customers and the contact rows are locked. A partyId is compared without
	 * regard to case, as the database does.
	 */
	@Test
	void onlyThePersonsThatNothingPointsAtWhenTheyAreLockedAreDeleted() {
		final var third = "c4f9d0a1-7b2e-4c3d-9e8f-0a1b2c3d4e03";
		when(customerRepository.findForUpdateByRegistryPartyIdIn(any())).thenReturn(List.of(reference(PERSON.toUpperCase())));
		when(contactRepository.findForUpdateByRegistryPartyIdIn(any())).thenReturn(List.of(reference(OTHER_PERSON)));
		when(registryPersonRepository.deleteUnreferencedByIdIn(List.of("row-3"))).thenReturn(1);

		final var deleted = writer.deleteUnreferencedPersons(List.of(person("row-1", PERSON), person("row-2", OTHER_PERSON), person("row-3", third)));

		assertThat(deleted).isOne();
		final var order = inOrder(customerRepository, contactRepository, registryPersonRepository);
		order.verify(customerRepository).findForUpdateByRegistryPartyIdIn(Set.of(PERSON, OTHER_PERSON, third));
		order.verify(contactRepository).findForUpdateByRegistryPartyIdIn(Set.of(PERSON, OTHER_PERSON, third));
		order.verify(registryPersonRepository).deleteUnreferencedByIdIn(List.of("row-3"));
	}

	@Test
	void nothingIsDeletedWhenEveryPersonIsPointedAt() {
		when(customerRepository.findForUpdateByRegistryPartyIdIn(any())).thenReturn(List.of(reference(PERSON)));

		assertThat(writer.deleteUnreferencedPersons(List.of(person("row-1", PERSON)))).isZero();

		verify(registryPersonRepository, never()).deleteUnreferencedByIdIn(any());
	}

	/**
	 * A customer that was deleted after the persons were read is not locked, written or created again.
	 */
	@Test
	void aCustomerThatHasBeenDeletedIsSkipped() {
		when(customerRepository.findKeysByRegistryPartyIdIn(any())).thenReturn(List.of(key(MUNICIPALITY_ID, PERSON)));
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PERSON)).thenReturn(Optional.empty());
		when(protectionService.writePerson(any(), any(), any())).thenReturn(true);

		writer.writePersons(CONTEXT, List.of(new PersonAnswer(PERSON, MUNICIPALITY_ID, new RegistryAnswer(SECRECY_MARKING, null, null, CALLED), null)));

		verify(protectionService, never()).recalculate(any());
		verify(customerRepository, never()).save(any());
		verifyNoInteractions(technicalLogService, customerAddressRepository);
	}

	/**
	 * The customers are locked by partyId and then municipality, before the persons' rows.
	 */
	@Test
	void theCustomersAreLockedInPartyIdOrderBeforeThePersonsRows() {
		final var customers = List.of(customer("2262", OTHER_PERSON), customer(MUNICIPALITY_ID, PERSON), customer("2262", PERSON));
		when(customerRepository.findKeysByRegistryPartyIdIn(any())).thenReturn(customers.stream().map(c -> key(c.getMunicipalityId(), c.getPartyId())).toList());
		customers.forEach(c -> when(customerRepository.findForUpdateByMunicipalityIdAndPartyId(c.getMunicipalityId(), c.getPartyId())).thenReturn(Optional.of(c)));

		writer.writePersons(CONTEXT, List.of(
			new PersonAnswer(OTHER_PERSON, "2262", new RegistryAnswer(NONE, null, null, CALLED), null),
			new PersonAnswer(PERSON, MUNICIPALITY_ID, new RegistryAnswer(NONE, null, null, CALLED), null)));

		final var order = inOrder(customerRepository, protectionService);
		order.verify(customerRepository).findForUpdateByMunicipalityIdAndPartyId("2262", PERSON);
		order.verify(customerRepository).findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PERSON);
		order.verify(customerRepository).findForUpdateByMunicipalityIdAndPartyId("2262", OTHER_PERSON);
		order.verify(protectionService).writePerson(PERSON, MUNICIPALITY_ID, new RegistryAnswer(NONE, null, null, CALLED));
		order.verify(protectionService).writePerson(OTHER_PERSON, "2262", new RegistryAnswer(NONE, null, null, CALLED));
	}

	/**
	 * A company that LegalEntity does not know gets the time of the call, and nothing else is written.
	 */
	@Test
	void aCompanyThatLegalEntityDoesNotKnowOnlyGetsTheTimeOfTheCall() {
		final var company = customer(MUNICIPALITY_ID, PERSON).withPartyType(ENTERPRISE).withRegistryPartyUnknown(true);
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PERSON)).thenReturn(Optional.of(company));

		writer.writeCompanies(CONTEXT, List.of(CompanyAnswer.notFound(new LockKey(MUNICIPALITY_ID, PERSON), CALLED)));

		assertThat(company.getLegalEntityNotFoundChecked()).isEqualTo(CALLED);
		assertThat(company.isRegistryPartyUnknown()).isTrue();
		assertThat(company.getName()).isNull();
		verify(protectionService).recalculate(company);
		verify(protectionService, never()).writePerson(any(), any(), any());
		verifyNoInteractions(enterpriseProfileService, customerAddressRepository, technicalLogService);
	}

	private static CustomerEntity customer(final String municipalityId, final String partyId) {
		return CustomerEntity.create()
			.withId(municipalityId + "-" + partyId)
			.withMunicipalityId(municipalityId)
			.withPartyId(partyId)
			.withPartyType(PRIVATE)
			.withRegistryPartyId(PERSON)
			.withProtectionLevel(NONE);
	}

	private static PersonKey person(final String id, final String partyId) {
		return new PersonKey() {

			@Override
			public String getId() {
				return id;
			}

			@Override
			public String getPartyId() {
				return partyId;
			}
		};
	}

	private static PersonReference reference(final String registryPartyId) {
		return () -> registryPartyId;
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
