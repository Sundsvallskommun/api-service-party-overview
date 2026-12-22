package se.sundsvall.partyoverview.service.engagement;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.api.model.ContactChannel;
import se.sundsvall.partyoverview.api.model.ContactPerson;
import se.sundsvall.partyoverview.api.model.Engagement;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.EngagementHistoryRepository;
import se.sundsvall.partyoverview.integration.db.EngagementRepository;
import se.sundsvall.partyoverview.integration.db.EngagementRoleRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementHistoryEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementRoleEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementRoleId;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.service.customer.ContactReader;
import se.sundsvall.partyoverview.service.model.Contacts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.partyoverview.integration.db.model.ObjectType.ERRAND;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;

@ExtendWith(MockitoExtension.class)
class EngagementServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = "81471222-5798-11e9-ae24-57fa13b361e1";
	private static final String CUSTOMER_ID = "customer-id";
	private static final String ENGAGEMENT_ID = "0d64beb2-3aa9-4a7c-8d5f-a5e1d1b3a6f1";
	private static final String OTHER_ENGAGEMENT_ID = "1d64beb2-3aa9-4a7c-8d5f-a5e1d1b3a6f2";
	private static final Pageable PAGEABLE = PageRequest.of(0, 20);
	private static final CustomerEntity CUSTOMER = CustomerEntity.create().withId(CUSTOMER_ID).withMunicipalityId(MUNICIPALITY_ID).withProtectionLevel(SECRECY_MARKING);

	@Mock
	private CustomerRepository customerRepositoryMock;

	@Mock
	private EngagementRepository engagementRepositoryMock;

	@Mock
	private EngagementRoleRepository engagementRoleRepositoryMock;

	@Mock
	private EngagementHistoryRepository engagementHistoryRepositoryMock;

	@Mock
	private ContactReader contactReaderMock;

	@InjectMocks
	private EngagementService engagementService;

	@AfterEach
	void verifyNoOtherCalls() {
		verifyNoMoreInteractions(customerRepositoryMock, engagementRepositoryMock, engagementRoleRepositoryMock, engagementHistoryRepositoryMock, contactReaderMock);
	}

	@ParameterizedTest(name = "namespaces {0} and object type {1}")
	@MethodSource("filters")
	void getEngagementsUsesTheQueryOfTheFilter(final List<String> namespaces, final ObjectType objectType) {
		final var engagements = List.of(engagement(ENGAGEMENT_ID), engagement(OTHER_ENGAGEMENT_ID));
		final Page<EngagementEntity> page = new PageImpl<>(engagements, PAGEABLE, 2);
		final var channels = List.of(ContactChannel.create().withType("EMAIL").withValue("anna@example.com"));
		final var contactPersons = List.of(ContactPerson.create().withName("Bo Berg"));
		when(customerRepositoryMock.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(CUSTOMER));
		stubQuery(namespaces, objectType, page);
		when(engagementRoleRepositoryMock.findByIdEngagementIdInOrderByIdEngagementIdAscIdRoleAsc(List.of(ENGAGEMENT_ID, OTHER_ENGAGEMENT_ID))).thenReturn(List.of(
			role(ENGAGEMENT_ID, "APPLICANT"), role(ENGAGEMENT_ID, "PROPERTY_OWNER")));
		when(contactReaderMock.readOfEngagements(MUNICIPALITY_ID, List.of(ENGAGEMENT_ID, OTHER_ENGAGEMENT_ID)))
			.thenReturn(Map.of(OTHER_ENGAGEMENT_ID, new Contacts(channels, contactPersons)));

		final var result = engagementService.getEngagements(MUNICIPALITY_ID, PARTY_ID, namespaces, objectType, PAGEABLE);

		assertThat(result.getTotalElements()).isEqualTo(2);
		assertThat(result.getContent()).extracting(Engagement::getId).containsExactly(ENGAGEMENT_ID, OTHER_ENGAGEMENT_ID);
		assertThat(result.getContent()).extracting(Engagement::getProtectionLevel).containsExactly("SECRECY_MARKING", "SECRECY_MARKING");
		assertThat(result.getContent().getFirst().getRoles()).containsExactly("APPLICANT", "PROPERTY_OWNER");
		assertThat(result.getContent().getFirst().getContactChannels()).isEmpty();
		assertThat(result.getContent().getFirst().getContactPersons()).isEmpty();
		assertThat(result.getContent().getLast().getRoles()).isEmpty();
		assertThat(result.getContent().getLast().getContactChannels()).isEqualTo(channels);
		assertThat(result.getContent().getLast().getContactPersons()).isEqualTo(contactPersons);
	}

	private static Stream<Arguments> filters() {
		return Stream.of(
			arguments(List.of(), null),
			arguments(List.of(), ERRAND),
			arguments(List.of("CONTACTCENTER"), null),
			arguments(List.of("CONTACTCENTER"), ERRAND));
	}

	private void stubQuery(final List<String> namespaces, final ObjectType objectType, final Page<EngagementEntity> page) {
		if (namespaces.isEmpty() && objectType == null) {
			when(engagementRepositoryMock.findByCustomerId(CUSTOMER_ID, PAGEABLE)).thenReturn(page);
		} else if (namespaces.isEmpty()) {
			when(engagementRepositoryMock.findByCustomerIdAndObjectType(CUSTOMER_ID, objectType, PAGEABLE)).thenReturn(page);
		} else if (objectType == null) {
			when(engagementRepositoryMock.findByCustomerIdAndNamespaceInOrCustomerIdAndNamespaceIsNull(CUSTOMER_ID, namespaces, CUSTOMER_ID, PAGEABLE)).thenReturn(page);
		} else {
			when(engagementRepositoryMock.findByCustomerIdAndObjectTypeAndNamespaceInOrCustomerIdAndObjectTypeAndNamespaceIsNull(CUSTOMER_ID, objectType, namespaces, CUSTOMER_ID, objectType,
				PAGEABLE)).thenReturn(page);
		}
	}

	@Test
	void getEngagementsEmptyPage() {
		when(customerRepositoryMock.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(CUSTOMER));
		when(engagementRepositoryMock.findByCustomerId(CUSTOMER_ID, PAGEABLE)).thenReturn(Page.empty(PAGEABLE));
		when(contactReaderMock.readOfEngagements(MUNICIPALITY_ID, List.of())).thenReturn(Map.of());

		assertThat(engagementService.getEngagements(MUNICIPALITY_ID, PARTY_ID, List.of(), null, PAGEABLE)).isEmpty();

		verifyNoInteractions(engagementRoleRepositoryMock);
	}

	@Test
	void getEngagementsOfUnknownCustomer() {
		when(customerRepositoryMock.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> engagementService.getEngagements(MUNICIPALITY_ID, PARTY_ID, List.of(), null, PAGEABLE))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(NOT_FOUND);
				assertThat(problem.getDetail()).isEqualTo("The customer is not found in the municipality");
			});
	}

	@Test
	void getEngagement() {
		final var channels = List.of(ContactChannel.create().withType("EMAIL").withValue("anna@example.com"));
		when(customerRepositoryMock.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(CUSTOMER));
		when(engagementRepositoryMock.findByIdAndCustomerId(ENGAGEMENT_ID, CUSTOMER_ID)).thenReturn(Optional.of(engagement(ENGAGEMENT_ID)));
		when(engagementRoleRepositoryMock.findByIdEngagementIdInOrderByIdEngagementIdAscIdRoleAsc(List.of(ENGAGEMENT_ID))).thenReturn(List.of(role(ENGAGEMENT_ID, "APPLICANT")));
		when(contactReaderMock.readOfEngagements(MUNICIPALITY_ID, List.of(ENGAGEMENT_ID))).thenReturn(Map.of(ENGAGEMENT_ID, new Contacts(channels, List.of())));

		final var result = engagementService.getEngagement(MUNICIPALITY_ID, PARTY_ID.toUpperCase(), ENGAGEMENT_ID.toUpperCase());

		assertThat(result.getId()).isEqualTo(ENGAGEMENT_ID);
		assertThat(result.getObjectType()).isEqualTo("ERRAND");
		assertThat(result.getProtectionLevel()).isEqualTo("SECRECY_MARKING");
		assertThat(result.getRoles()).containsExactly("APPLICANT");
		assertThat(result.getContactChannels()).isEqualTo(channels);
	}

	@Test
	void getEngagementOfAnotherCustomer() {
		when(customerRepositoryMock.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(CUSTOMER));
		when(engagementRepositoryMock.findByIdAndCustomerId(ENGAGEMENT_ID, CUSTOMER_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> engagementService.getEngagement(MUNICIPALITY_ID, PARTY_ID, ENGAGEMENT_ID))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(NOT_FOUND);
				assertThat(problem.getDetail()).isEqualTo("The engagement is not found at the customer");
			});
	}

	@Test
	void getHistory() {
		final var history = new PageImpl<>(List.of(EngagementHistoryEntity.create().withType("CREATED")), PAGEABLE, 1);
		when(customerRepositoryMock.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(CUSTOMER));
		when(engagementRepositoryMock.findByIdAndCustomerId(ENGAGEMENT_ID, CUSTOMER_ID)).thenReturn(Optional.of(engagement(ENGAGEMENT_ID)));
		when(engagementHistoryRepositoryMock.findByEngagementId(ENGAGEMENT_ID, PAGEABLE)).thenReturn(history);

		final var result = engagementService.getHistory(MUNICIPALITY_ID, PARTY_ID, ENGAGEMENT_ID, PAGEABLE);

		assertThat(result.getContent()).singleElement().satisfies(entry -> assertThat(entry.getType()).isEqualTo("CREATED"));
		verify(engagementHistoryRepositoryMock).findByEngagementId(ENGAGEMENT_ID, PAGEABLE);
	}

	@Test
	void getHistoryOfAnotherCustomersEngagement() {
		when(customerRepositoryMock.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(CUSTOMER));
		when(engagementRepositoryMock.findByIdAndCustomerId(ENGAGEMENT_ID, CUSTOMER_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> engagementService.getHistory(MUNICIPALITY_ID, PARTY_ID, ENGAGEMENT_ID, PAGEABLE))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(NOT_FOUND));

		verifyNoInteractions(engagementHistoryRepositoryMock);
	}

	private static EngagementEntity engagement(final String id) {
		return EngagementEntity.create().withId(id).withObjectType(ERRAND);
	}

	private static EngagementRoleEntity role(final String engagementId, final String role) {
		return EngagementRoleEntity.create().withId(EngagementRoleId.create().withEngagementId(engagementId).withRole(role));
	}
}
