package se.sundsvall.partyoverview.service;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.partyoverview.integration.db.ContactRepository;
import se.sundsvall.partyoverview.integration.db.ContactRepository.ContactRow;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.EngagementRepository;
import se.sundsvall.partyoverview.integration.db.NoteRepository;
import se.sundsvall.partyoverview.integration.db.SourceObjectRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.service.model.LogContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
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
