package se.sundsvall.partyoverview.service;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.dept44.requestid.RequestId;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.api.model.ContactChannel;
import se.sundsvall.partyoverview.api.model.EnterpriseProfile;
import se.sundsvall.partyoverview.api.model.Workplace;
import se.sundsvall.partyoverview.integration.db.CustomerAddressRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.DeadlockRetry;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.SourceObjectRepository;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.CustomerAddressEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.RegistryPersonEntity;
import se.sundsvall.partyoverview.integration.db.model.SourceObjectEntity;
import se.sundsvall.partyoverview.service.enterprise.EnterpriseProfileReader;
import se.sundsvall.partyoverview.service.model.Contacts;
import se.sundsvall.partyoverview.service.model.LogContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POPULATION_REGISTRATION_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POSTAL_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.ENTERPRISE;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = "81471222-5798-11e9-ae24-57fa13b361e1";
	private static final String CUSTOMER_ID = "customer-id";
	private static final List<String> NAMESPACES = List.of("CONTACTCENTER");

	@Mock
	private CustomerRepository customerRepositoryMock;

	@Mock
	private CustomerAddressRepository customerAddressRepositoryMock;

	@Mock
	private RegistryPersonRepository registryPersonRepositoryMock;

	@Mock
	private ContactReader contactReaderMock;

	@Mock
	private EnterpriseProfileReader enterpriseProfileReaderMock;

	@Mock
	private SourceObjectRepository sourceObjectRepositoryMock;

	@Mock
	private CustomerDeletion customerDeletionMock;

	@Mock
	private DeadlockRetry deadlockRetryMock;

	@InjectMocks
	private CustomerService customerService;

	@AfterEach
	void verifyNoOtherCalls() {
		RequestId.reset();
		verifyNoMoreInteractions(customerRepositoryMock, customerAddressRepositoryMock, registryPersonRepositoryMock, contactReaderMock, enterpriseProfileReaderMock,
			sourceObjectRepositoryMock, customerDeletionMock, deadlockRetryMock);
	}

	@Test
	void getPrivateCustomer() {
		final var customer = CustomerEntity.create().withId(CUSTOMER_ID).withMunicipalityId(MUNICIPALITY_ID).withPartyId(PARTY_ID).withPartyType(PRIVATE)
			.withProtectionLevel(SECRECY_MARKING).withRegistryPartyId(PARTY_ID).withName("Anna Andersson");
		final var channels = List.of(ContactChannel.create().withType("PHONE").withValue("0701234567"));
		when(customerRepositoryMock.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(customer));
		when(registryPersonRepositoryMock.findByPartyId(PARTY_ID)).thenReturn(Optional.of(RegistryPersonEntity.create().withClassified("J")));
		when(customerAddressRepositoryMock.findByCustomerIdOrderByAddressStreetAscIdAsc(CUSTOMER_ID)).thenReturn(List.of(
			CustomerAddressEntity.create().withAddress(AddressEmbeddable.create().withAddressType(POPULATION_REGISTRATION_ADDRESS).withStreet("A-gatan 1")),
			CustomerAddressEntity.create().withAddress(AddressEmbeddable.create().withAddressType(POSTAL_ADDRESS).withStreet("B-gatan 1"))));
		when(contactReaderMock.readOwn(customer, NAMESPACES)).thenReturn(new Contacts(channels, List.of()));
		when(enterpriseProfileReaderMock.readProfile(CUSTOMER_ID)).thenReturn(Optional.empty());

		final var result = customerService.getCustomer(MUNICIPALITY_ID, PARTY_ID.toUpperCase(), NAMESPACES);

		assertThat(result.getPartyId()).isEqualTo(PARTY_ID);
		assertThat(result.getPartyType()).isEqualTo("PRIVATE");
		assertThat(result.getProtectionLevel()).isEqualTo("SECRECY_MARKING");
		assertThat(result.getClassified()).isEqualTo("J");
		assertThat(result.getProtectedNr()).isNull();
		assertThat(result.getName()).isEqualTo("Anna Andersson");
		assertThat(result.getAddresses()).extracting(address -> address.getType()).containsExactly("POSTAL_ADDRESS", "POPULATION_REGISTRATION_ADDRESS");
		assertThat(result.getContactChannels()).isEqualTo(channels);
		assertThat(result.getContactPersons()).isEmpty();
		assertThat(result.getEnterpriseProfile()).isNull();
	}

	@Test
	void getCompanyWithoutRegistryParty() {
		final var customer = CustomerEntity.create().withId(CUSTOMER_ID).withMunicipalityId(MUNICIPALITY_ID).withPartyId(PARTY_ID).withPartyType(ENTERPRISE).withProtectionLevel(NONE);
		final var profile = EnterpriseProfile.create().withCompanyForm("Aktiebolag");
		when(customerRepositoryMock.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(customer));
		when(customerAddressRepositoryMock.findByCustomerIdOrderByAddressStreetAscIdAsc(CUSTOMER_ID)).thenReturn(List.of());
		when(contactReaderMock.readOwn(customer, List.of())).thenReturn(Contacts.none());
		when(enterpriseProfileReaderMock.readProfile(CUSTOMER_ID)).thenReturn(Optional.of(profile));

		final var result = customerService.getCustomer(MUNICIPALITY_ID, PARTY_ID, List.of());

		assertThat(result.getEnterpriseProfile()).isSameAs(profile);
		assertThat(result.getClassified()).isNull();
		verifyNoInteractions(registryPersonRepositoryMock);
	}

	@Test
	void getCustomerWithoutRegistryPersonRow() {
		final var customer = CustomerEntity.create().withId(CUSTOMER_ID).withPartyId(PARTY_ID).withPartyType(PRIVATE).withProtectionLevel(NONE).withRegistryPartyId(PARTY_ID);
		when(customerRepositoryMock.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(customer));
		when(registryPersonRepositoryMock.findByPartyId(PARTY_ID)).thenReturn(Optional.empty());
		when(customerAddressRepositoryMock.findByCustomerIdOrderByAddressStreetAscIdAsc(CUSTOMER_ID)).thenReturn(List.of());
		when(contactReaderMock.readOwn(customer, List.of())).thenReturn(Contacts.none());
		when(enterpriseProfileReaderMock.readProfile(CUSTOMER_ID)).thenReturn(Optional.empty());

		final var result = customerService.getCustomer(MUNICIPALITY_ID, PARTY_ID, List.of());

		assertThat(result.getClassified()).isNull();
		assertThat(result.getProtectedNr()).isNull();
	}

	@Test
	void getCustomerNotFound() {
		when(customerRepositoryMock.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> customerService.getCustomer(MUNICIPALITY_ID, PARTY_ID, List.of()))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(NOT_FOUND);
				assertThat(problem.getDetail()).isEqualTo("The customer is not found in the municipality");
			});
	}

	@Test
	void getWorkplacesWithTheCustomersProtectionLevel() {
		final var customer = CustomerEntity.create().withId(CUSTOMER_ID).withProtectionLevel(SECRECY_MARKING);
		final var pageable = PageRequest.of(1, 5);
		final Page<Workplace> page = new PageImpl<>(List.of(Workplace.create().withCfarNumber("31107162"), Workplace.create().withCfarNumber("31107163")), pageable, 7);
		when(customerRepositoryMock.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(customer));
		when(enterpriseProfileReaderMock.readWorkplaces(CUSTOMER_ID, pageable)).thenReturn(page);

		final var result = customerService.getWorkplaces(MUNICIPALITY_ID, PARTY_ID, pageable);

		assertThat(result.getPageable()).isEqualTo(pageable);
		assertThat(result.getTotalElements()).isEqualTo(7);
		assertThat(result.getContent()).extracting(Workplace::getCfarNumber, Workplace::getProtectionLevel)
			.containsExactly(tuple("31107162", "SECRECY_MARKING"), tuple("31107163", "SECRECY_MARKING"));
	}

	@Test
	void getWorkplacesOfUnknownCustomer() {
		when(customerRepositoryMock.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.empty());

		final var pageable = PageRequest.of(0, 20);
		assertThatThrownBy(() -> customerService.getWorkplaces(MUNICIPALITY_ID, PARTY_ID, pageable))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(NOT_FOUND));
	}

	@Test
	void deleteCustomerLocksTheSourceRowsAndDeletesThePersonInOneRetriedTransaction() {
		final var sourceObjects = List.of(SourceObjectEntity.create());
		RequestId.init("request-id");
		runTheWork();
		when(sourceObjectRepositoryMock.findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdOrderBySource(MUNICIPALITY_ID, ObjectType.CUSTOMER, PARTY_ID))
			.thenReturn(sourceObjects);
		when(customerDeletionMock.deletePerson(any(), eq(MUNICIPALITY_ID), eq(PARTY_ID), same(sourceObjects))).thenReturn(true);

		customerService.deleteCustomer(MUNICIPALITY_ID, PARTY_ID.toUpperCase(), caller());

		verify(deadlockRetryMock).execute(any());
		verify(sourceObjectRepositoryMock).findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdOrderBySource(MUNICIPALITY_ID, ObjectType.CUSTOMER, PARTY_ID);
		verify(customerDeletionMock).deletePerson(eq(LogContext.rest("request-id", "joe01doe")), eq(MUNICIPALITY_ID), eq(PARTY_ID), same(sourceObjects));
	}

	@Test
	void deleteCustomerGives404WhenThePersonIsNeitherACustomerNorAContactPerson() {
		runTheWork();
		when(sourceObjectRepositoryMock.findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdOrderBySource(MUNICIPALITY_ID, ObjectType.CUSTOMER, PARTY_ID))
			.thenReturn(List.of());
		when(customerDeletionMock.deletePerson(any(), eq(MUNICIPALITY_ID), eq(PARTY_ID), eq(List.of()))).thenReturn(false);

		assertThatThrownBy(() -> customerService.deleteCustomer(MUNICIPALITY_ID, PARTY_ID, caller()))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(NOT_FOUND);
				assertThat(problem.getDetail()).isEqualTo("The party is neither a customer nor a contact person at a customer in the municipality");
			});

		verify(deadlockRetryMock).execute(any());
		verify(sourceObjectRepositoryMock).findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdOrderBySource(MUNICIPALITY_ID, ObjectType.CUSTOMER, PARTY_ID);
		verify(customerDeletionMock).deletePerson(any(), eq(MUNICIPALITY_ID), eq(PARTY_ID), eq(List.of()));
	}

	private void runTheWork() {
		when(deadlockRetryMock.execute(any())).thenAnswer(invocation -> invocation.<Supplier<?>>getArgument(0).get());
	}

	private static Identifier caller() {
		return Identifier.create().withType(Identifier.Type.AD_ACCOUNT).withValue("joe01doe").withTypeString("adAccount");
	}
}
