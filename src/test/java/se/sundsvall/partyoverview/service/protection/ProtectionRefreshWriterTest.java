package se.sundsvall.partyoverview.service.protection;

import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.partyoverview.integration.db.ContactRepository;
import se.sundsvall.partyoverview.integration.db.CustomerAddressRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository.CustomerKey;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.MissingPerson;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.PersonKey;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.PersonReference;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.RegistryPersonEntity;
import se.sundsvall.partyoverview.service.customer.CustomerLocker;
import se.sundsvall.partyoverview.service.customer.ProtectionService;
import se.sundsvall.partyoverview.service.customer.RegistryNameAddressWriter;
import se.sundsvall.partyoverview.service.enterprise.EnterpriseProfileService;
import se.sundsvall.partyoverview.service.model.LockKey;
import se.sundsvall.partyoverview.service.model.LogContext;
import se.sundsvall.partyoverview.service.model.RegistryAnswer;
import se.sundsvall.partyoverview.service.protection.ProtectionRefreshWriter.WrittenCompanies;
import se.sundsvall.partyoverview.service.technicallog.TechnicalLogWriter;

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
	private TechnicalLogWriter technicalLogWriter;

	@Mock
	private EntityManager entityManager;

	private ProtectionRefreshWriter writer;

	@BeforeEach
	void setUp() {
		writer = new ProtectionRefreshWriter(customerRepository, contactRepository, registryPersonRepository, new CustomerLocker(customerRepository),
			new RegistryNameAddressWriter(customerAddressRepository), protectionService, enterpriseProfileService, technicalLogWriter, entityManager);
	}

	/**
	 * The customers and then the contact rows that point at the persons are locked, then the rows of the persons that
	 * nothing points at, in partyId order, and last those rows are deleted. A row whose person is gone when it is locked
	 * is not deleted.
	 */
	@Test
	void onlyThePersonsThatNothingPointsAtWhenTheyAreLockedAreDeleted() {
		final var third = "c4f9d0a1-7b2e-4c3d-9e8f-0a1b2c3d4e03";
		final var fourth = "0b1c2d3e-4f5a-4b6c-8d7e-9f0a1b2c3d04";
		final var gone = "f5e4d3c2-b1a0-4f9e-8d7c-6b5a4f3e2d05";
		final var partyIds = Set.of(PERSON, OTHER_PERSON, third, fourth, gone);
		when(customerRepository.findForUpdateByRegistryPartyIdIn(any())).thenReturn(List.of(reference(PERSON)));
		when(contactRepository.findForUpdateByRegistryPartyIdIn(any())).thenReturn(List.of(reference(OTHER_PERSON)));
		when(registryPersonRepository.findForUpdateByPartyId(third)).thenReturn(Optional.of(RegistryPersonEntity.create().withId("row-3").withPartyId(third)));
		when(registryPersonRepository.findForUpdateByPartyId(fourth)).thenReturn(Optional.of(RegistryPersonEntity.create().withId("row-4").withPartyId(fourth)));
		when(registryPersonRepository.findForUpdateByPartyId(gone)).thenReturn(Optional.empty());
		when(registryPersonRepository.deleteUnreferencedByIdIn(List.of("row-4", "row-3"))).thenReturn(2);

		final var deleted = writer.deleteUnreferencedPersons(List.of(person("row-1", PERSON), person("row-2", OTHER_PERSON), person("row-3", third), person("row-4", fourth),
			person("row-5", gone)));

		assertThat(deleted).isEqualTo(2);
		final var order = inOrder(customerRepository, contactRepository, registryPersonRepository);
		order.verify(customerRepository).findForUpdateByRegistryPartyIdIn(partyIds);
		order.verify(contactRepository).findForUpdateByRegistryPartyIdIn(partyIds);
		order.verify(registryPersonRepository).findForUpdateByPartyId(fourth);
		order.verify(registryPersonRepository).findForUpdateByPartyId(third);
		order.verify(registryPersonRepository).findForUpdateByPartyId(gone);
		order.verify(registryPersonRepository).deleteUnreferencedByIdIn(List.of("row-4", "row-3"));
		verify(registryPersonRepository, never()).findForUpdateByPartyId(PERSON);
		verify(registryPersonRepository, never()).findForUpdateByPartyId(OTHER_PERSON);
	}

	@Test
	void nothingIsDeletedWhenEveryPersonIsPointedAt() {
		when(customerRepository.findForUpdateByRegistryPartyIdIn(any())).thenReturn(List.of(reference(PERSON)));

		assertThat(writer.deleteUnreferencedPersons(List.of(person("row-1", PERSON)))).isZero();

		verify(registryPersonRepository, never()).findForUpdateByPartyId(any());
		verify(registryPersonRepository, never()).deleteUnreferencedByIdIn(any());
	}

	/**
	 * Only the rows that were created are counted, not a row that another transaction created after the persons were
	 * read.
	 */
	@Test
	void recreatePersonsCountsTheRowsItCreated() {
		when(protectionService.writePerson(PERSON, MUNICIPALITY_ID, null)).thenReturn(true);
		when(protectionService.writePerson(OTHER_PERSON, MUNICIPALITY_ID, null)).thenReturn(false);

		assertThat(writer.recreatePersons(CONTEXT, List.of(missingPerson(PERSON), missingPerson(OTHER_PERSON)))).isOne();
	}

	/**
	 * An answer that a later call's stored answer rejects is not counted.
	 */
	@Test
	void writePersonsCountsTheRowsThatTookTheAnswer() {
		final var answer = new RegistryAnswer(NONE, null, null, CALLED);
		when(protectionService.writePerson(PERSON, MUNICIPALITY_ID, answer)).thenReturn(true);
		when(protectionService.writePerson(OTHER_PERSON, MUNICIPALITY_ID, answer)).thenReturn(false);

		assertThat(writer.writePersons(CONTEXT, List.of(new PersonAnswer(PERSON, MUNICIPALITY_ID, answer, null), new PersonAnswer(OTHER_PERSON, MUNICIPALITY_ID, answer,
			null)))).isOne();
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
		verifyNoInteractions(technicalLogWriter, customerAddressRepository);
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
	 * A company that LegalEntity does not know gets the time of the call, and nothing else is written. A company that has
	 * been deleted is not counted.
	 */
	@Test
	void aCompanyThatLegalEntityDoesNotKnowOnlyGetsTheTimeOfTheCall() {
		final var company = customer(MUNICIPALITY_ID, PERSON).withPartyType(ENTERPRISE).withRegistryPartyUnknown(true);
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PERSON)).thenReturn(Optional.of(company));
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, OTHER_PERSON)).thenReturn(Optional.empty());

		final var written = writer.writeCompanies(CONTEXT, List.of(CompanyAnswer.notFound(new LockKey(MUNICIPALITY_ID, PERSON), CALLED),
			CompanyAnswer.notFound(new LockKey(MUNICIPALITY_ID, OTHER_PERSON), CALLED)));

		assertThat(written).isEqualTo(new WrittenCompanies(0, 1));
		assertThat(company.getLegalEntityNotFoundChecked()).isEqualTo(CALLED);
		assertThat(company.isRegistryPartyUnknown()).isTrue();
		assertThat(company.getName()).isNull();
		verify(protectionService).recalculate(company);
		verify(protectionService, never()).writePerson(any(), any(), any());
		verifyNoInteractions(enterpriseProfileService, customerAddressRepository, technicalLogWriter);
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

	private static MissingPerson missingPerson(final String partyId) {
		return new MissingPerson() {

			@Override
			public String getPartyId() {
				return partyId;
			}

			@Override
			public String getMunicipalityId() {
				return MUNICIPALITY_ID;
			}
		};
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
