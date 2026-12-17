package se.sundsvall.partyoverview.service;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.PessimisticLockingFailureException;
import se.sundsvall.partyoverview.integration.db.ContactRepository;
import se.sundsvall.partyoverview.integration.db.ContactRepository.ContactRow;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.EngagementRepository;
import se.sundsvall.partyoverview.integration.db.NoteRepository;
import se.sundsvall.partyoverview.integration.db.SourceObjectRepository;
import se.sundsvall.partyoverview.integration.db.model.ContactSource;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.SourceObjectEntity;
import se.sundsvall.partyoverview.service.model.LogContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CONTACT_REMOVED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CUSTOMER_DELETED;

@ExtendWith(MockitoExtension.class)
class CustomerDeletionTest {

	private static final LogContext CONTEXT = LogContext.rest("request-id", "joe01doe");

	@Mock
	private CustomerRepository customerRepository;

	@Mock
	private EngagementRepository engagementRepository;

	@Mock
	private NoteRepository noteRepository;

	@Mock
	private ContactRepository contactRepository;

	@Mock
	private SourceObjectRepository sourceObjectRepository;

	@Mock
	private TechnicalLogService technicalLogService;

	@InjectMocks
	private CustomerDeletion customerDeletion;

	@Test
	void aCustomerWithNothingLeftIsUnused() {
		final var customer = customer();

		assertThat(customerDeletion.isUnused(customer)).isTrue();

		verify(engagementRepository).existsByCustomerId("customer-id");
		verify(noteRepository).existsByCustomerId("customer-id");
		verify(contactRepository).existsByCustomerIdAndSource("customer-id", "REST");
		verify(sourceObjectRepository).existsByMunicipalityIdAndObjectTypeAndObjectIdAndDeletedFalse("2281", ObjectType.CUSTOMER, "party-id");
	}

	@Test
	void anEngagementKeepsTheCustomer() {
		when(engagementRepository.existsByCustomerId("customer-id")).thenReturn(true);

		assertThat(customerDeletion.isUnused(customer())).isFalse();
		verifyNoInteractions(noteRepository, contactRepository, sourceObjectRepository);
	}

	@Test
	void aNoteKeepsTheCustomer() {
		when(noteRepository.existsByCustomerId("customer-id")).thenReturn(true);

		assertThat(customerDeletion.isUnused(customer())).isFalse();
	}

	@Test
	void aContactPersonFromRestKeepsTheCustomer() {
		when(contactRepository.existsByCustomerIdAndSource("customer-id", "REST")).thenReturn(true);

		assertThat(customerDeletion.isUnused(customer())).isFalse();
	}

	@Test
	void customerDataKeepsTheCustomer() {
		when(sourceObjectRepository.existsByMunicipalityIdAndObjectTypeAndObjectIdAndDeletedFalse("2281", ObjectType.CUSTOMER, "party-id")).thenReturn(true);

		assertThat(customerDeletion.isUnused(customer())).isFalse();
	}

	@Test
	void removeContactRowsLogsOncePerCustomerAndSource() {
		final var rows = List.of(row("row-1", "c-2", "p-2", "CASE_DATA"), row("row-2", "c-2", "p-2", "CASE_DATA"), row("row-3", "c-2", "p-2", "OTHER"),
			row("row-4", "c-1", "p-1", "CASE_DATA"));

		customerDeletion.removeContactRows(CONTEXT, "2281", rows);

		final var order = inOrder(technicalLogService, contactRepository);
		order.verify(technicalLogService).log(CONTEXT.forContactRemoved("CASE_DATA"), "c-1", "2281", "p-1", CONTACT_REMOVED, null);
		order.verify(technicalLogService).log(CONTEXT.forContactRemoved("CASE_DATA"), "c-2", "2281", "p-2", CONTACT_REMOVED, null);
		order.verify(technicalLogService).log(CONTEXT.forContactRemoved("OTHER"), "c-2", "2281", "p-2", CONTACT_REMOVED, null);
		order.verify(contactRepository).deleteAllByIdIn(List.of("row-1", "row-2", "row-3", "row-4"));
		verifyNoMoreInteractions(technicalLogService, contactRepository);
	}

	@Test
	void removeNoContactRows() {
		customerDeletion.removeContactRows(CONTEXT, "2281", List.of());

		verifyNoInteractions(technicalLogService, contactRepository);
	}

	@Test
	void deleteLogsBeforeTheCustomersAreDeleted() {
		final var customer = customer();

		customerDeletion.delete(CONTEXT, List.of(customer));

		final var order = inOrder(technicalLogService, customerRepository);
		order.verify(technicalLogService).log(CONTEXT, customer, CUSTOMER_DELETED);
		order.verify(customerRepository).deleteAllByIdIn(List.of("customer-id"));
	}

	@Test
	void deleteNoCustomers() {
		customerDeletion.delete(CONTEXT, List.of());

		verifyNoInteractions(technicalLogService, customerRepository);
	}

	@Test
	void deleteIfUnusedKeepsACustomerThatHasSomethingLeft() {
		when(noteRepository.existsByCustomerId("customer-id")).thenReturn(true);

		assertThat(customerDeletion.deleteIfUnused(CONTEXT, customer())).isFalse();

		verify(contactRepository, never()).findRowsByPartyIdAndCustomerMunicipalityIdAndCustomerPartyIdNotAndSourceNotIn(any(), any(), any(), any());
		verify(customerRepository, never()).deleteAllByIdIn(any());
		verifyNoInteractions(technicalLogService);
	}

	@Test
	void deleteIfUnusedDeletesTheCustomerAndThePersonsRowsFromTheSources() {
		final var customer = customer();
		final var rows = List.of(row("row-1", "c-2", "p-2", "CASE_DATA"));
		when(contactRepository.findRowsByPartyIdAndCustomerMunicipalityIdAndCustomerPartyIdNotAndSourceNotIn("party-id", "2281", "party-id", ContactSource.ALL))
			.thenReturn(rows);

		assertThat(customerDeletion.deleteIfUnused(CONTEXT, customer)).isTrue();

		final var order = inOrder(technicalLogService, contactRepository, customerRepository);
		order.verify(technicalLogService).log(CONTEXT.forContactRemoved("CASE_DATA"), "c-2", "2281", "p-2", CONTACT_REMOVED, null);
		order.verify(contactRepository).deleteAllByIdIn(List.of("row-1"));
		order.verify(technicalLogService).log(CONTEXT, customer, CUSTOMER_DELETED);
		order.verify(customerRepository).deleteAllByIdIn(List.of("customer-id"));
	}

	@Test
	void lockAndDeleteIfUnusedLocksTheSourceObjectsBeforeTheCustomer() {
		final var customer = customer();
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId("2281", "party-id")).thenReturn(Optional.of(customer));

		assertThat(customerDeletion.lockAndDeleteIfUnused(CONTEXT, "2281", "party-id")).isTrue();

		final var order = inOrder(sourceObjectRepository, customerRepository, engagementRepository);
		order.verify(sourceObjectRepository).findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdOrderBySource("2281", ObjectType.CUSTOMER, "party-id");
		order.verify(customerRepository).findForUpdateByMunicipalityIdAndPartyId("2281", "party-id");
		order.verify(engagementRepository).existsByCustomerId("customer-id");
		order.verify(customerRepository).deleteAllByIdIn(List.of("customer-id"));
	}

	@Test
	void lockAndDeleteIfUnusedKeepsACustomerThatHasSomethingLeftAfterTheLock() {
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId("2281", "party-id")).thenReturn(Optional.of(customer()));
		when(engagementRepository.existsByCustomerId("customer-id")).thenReturn(true);

		assertThat(customerDeletion.lockAndDeleteIfUnused(CONTEXT, "2281", "party-id")).isFalse();

		verify(customerRepository, never()).deleteAllByIdIn(any());
		verifyNoInteractions(technicalLogService);
	}

	@Test
	void lockAndDeleteIfUnusedOfADeletedCustomer() {
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId("2281", "party-id")).thenReturn(Optional.empty());

		assertThat(customerDeletion.lockAndDeleteIfUnused(CONTEXT, "2281", "party-id")).isFalse();

		verifyNoInteractions(engagementRepository, technicalLogService);
		verify(customerRepository, never()).deleteAllByIdIn(any());
	}

	/**
	 * The customer is locked after the source rows, which the caller locked, and deleted last, after the contact rows.
	 */
	@Test
	void deletePersonRemovesTheContactRowsMakesTheSourceRowsTombstonesAndDeletesTheCustomerLast() {
		final var customer = customer();
		final var sourceObjects = List.of(SourceObjectEntity.create(), SourceObjectEntity.create());
		final var rows = List.of(row("row-1", "c-2", "p-2", "CASE_DATA"));
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId("2281", "party-id")).thenReturn(Optional.of(customer));
		when(sourceObjectRepository.countByMunicipalityIdAndObjectTypeAndObjectId("2281", ObjectType.CUSTOMER, "party-id")).thenReturn(2L);
		when(contactRepository.findRowsByPartyIdAndCustomerMunicipalityIdAndCustomerPartyIdNot("party-id", "2281", "party-id")).thenReturn(rows);

		assertThat(customerDeletion.deletePerson(CONTEXT, "2281", "party-id", sourceObjects)).isTrue();

		assertThat(sourceObjects).allSatisfy(row -> assertThat(row.isDeleted()).isTrue());
		final var order = inOrder(customerRepository, sourceObjectRepository, contactRepository, technicalLogService);
		order.verify(customerRepository).findForUpdateByMunicipalityIdAndPartyId("2281", "party-id");
		order.verify(sourceObjectRepository).countByMunicipalityIdAndObjectTypeAndObjectId("2281", ObjectType.CUSTOMER, "party-id");
		order.verify(contactRepository).deleteAllByIdIn(List.of("row-1"));
		order.verify(technicalLogService).log(CONTEXT, customer, CUSTOMER_DELETED);
		order.verify(customerRepository).deleteAllByIdIn(List.of("customer-id"));
	}

	@Test
	void deletePersonLocksTheSourceRowsItselfBeforeTheCustomer() {
		final var sourceObjects = List.of(SourceObjectEntity.create());
		when(sourceObjectRepository.findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdOrderBySource("2281", ObjectType.CUSTOMER, "party-id")).thenReturn(sourceObjects);
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId("2281", "party-id")).thenReturn(Optional.of(customer()));
		when(sourceObjectRepository.countByMunicipalityIdAndObjectTypeAndObjectId("2281", ObjectType.CUSTOMER, "party-id")).thenReturn(1L);
		when(contactRepository.findRowsByPartyIdAndCustomerMunicipalityIdAndCustomerPartyIdNot("party-id", "2281", "party-id")).thenReturn(List.of());

		assertThat(customerDeletion.deletePerson(CONTEXT, "2281", "party-id")).isTrue();

		assertThat(sourceObjects.getFirst().isDeleted()).isTrue();
		final var order = inOrder(sourceObjectRepository, customerRepository);
		order.verify(sourceObjectRepository).findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdOrderBySource("2281", ObjectType.CUSTOMER, "party-id");
		order.verify(customerRepository).findForUpdateByMunicipalityIdAndPartyId("2281", "party-id");
		order.verify(customerRepository).deleteAllByIdIn(List.of("customer-id"));
	}

	@Test
	void deletePersonOfAPersonWhoIsOnlyAContactPerson() {
		final var rows = List.of(row("row-1", "c-2", "p-2", "CASE_DATA"));
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId("2281", "party-id")).thenReturn(Optional.empty());
		when(sourceObjectRepository.countByMunicipalityIdAndObjectTypeAndObjectId("2281", ObjectType.CUSTOMER, "party-id")).thenReturn(0L);
		when(contactRepository.findRowsByPartyIdAndCustomerMunicipalityIdAndCustomerPartyIdNot("party-id", "2281", "party-id")).thenReturn(rows);

		assertThat(customerDeletion.deletePerson(CONTEXT, "2281", "party-id", List.of())).isTrue();

		verify(contactRepository).deleteAllByIdIn(List.of("row-1"));
		verify(customerRepository, never()).deleteAllByIdIn(any());
	}

	@Test
	void deletePersonOfAPersonWhoIsNeitherACustomerNorAContactPerson() {
		final var tombstone = SourceObjectEntity.create();
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId("2281", "party-id")).thenReturn(Optional.empty());
		when(sourceObjectRepository.countByMunicipalityIdAndObjectTypeAndObjectId("2281", ObjectType.CUSTOMER, "party-id")).thenReturn(1L);
		when(contactRepository.findRowsByPartyIdAndCustomerMunicipalityIdAndCustomerPartyIdNot("party-id", "2281", "party-id")).thenReturn(List.of());

		assertThat(customerDeletion.deletePerson(CONTEXT, "2281", "party-id", List.of(tombstone))).isFalse();

		verify(customerRepository, never()).deleteAllByIdIn(any());
		verifyNoInteractions(technicalLogService);
	}

	@Test
	void deletePersonFailsWhenAnotherSourcesRowWasCommittedAfterTheLock() {
		final var sourceObjects = List.of(SourceObjectEntity.create());
		when(customerRepository.findForUpdateByMunicipalityIdAndPartyId("2281", "party-id")).thenReturn(Optional.of(customer()));
		when(sourceObjectRepository.countByMunicipalityIdAndObjectTypeAndObjectId("2281", ObjectType.CUSTOMER, "party-id")).thenReturn(2L);

		assertThatThrownBy(() -> customerDeletion.deletePerson(CONTEXT, "2281", "party-id", sourceObjects))
			.isInstanceOf(PessimisticLockingFailureException.class);

		assertThat(sourceObjects.getFirst().isDeleted()).isFalse();
		verifyNoInteractions(contactRepository, technicalLogService);
		verify(customerRepository, never()).deleteAllByIdIn(any());
	}

	private static CustomerEntity customer() {
		return CustomerEntity.create().withId("customer-id").withMunicipalityId("2281").withPartyId("party-id");
	}

	private static ContactRow row(final String id, final String customerId, final String customerPartyId, final String source) {
		final var row = mock(ContactRow.class);
		when(row.getId()).thenReturn(id);
		when(row.getCustomerId()).thenReturn(customerId);
		when(row.getCustomerPartyId()).thenReturn(customerPartyId);
		when(row.getSource()).thenReturn(source);
		return row;
	}
}
