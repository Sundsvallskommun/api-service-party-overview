package se.sundsvall.partyoverview.service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.partyoverview.integration.db.ContactRepository;
import se.sundsvall.partyoverview.integration.db.ContactRepository.ContactRow;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.EngagementRepository;
import se.sundsvall.partyoverview.integration.db.NoteRepository;
import se.sundsvall.partyoverview.integration.db.SourceObjectRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.service.model.LogContext;

import static org.springframework.transaction.annotation.Propagation.MANDATORY;
import static se.sundsvall.partyoverview.integration.db.model.ContactSource.REST;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CONTACT_REMOVED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CUSTOMER_DELETED;

/**
 * Deletes customers and the contact rows of deleted persons at other customers, and writes the technical log for them
 * (§3.6). Is called in the transaction that has locked the customers.
 */
@Component
@Transactional(propagation = MANDATORY)
public class CustomerDeletion {

	private final CustomerRepository customerRepository;
	private final EngagementRepository engagementRepository;
	private final NoteRepository noteRepository;
	private final ContactRepository contactRepository;
	private final SourceObjectRepository sourceObjectRepository;
	private final TechnicalLogService technicalLogService;

	public CustomerDeletion(final CustomerRepository customerRepository, final EngagementRepository engagementRepository, final NoteRepository noteRepository,
		final ContactRepository contactRepository, final SourceObjectRepository sourceObjectRepository, final TechnicalLogService technicalLogService) {
		this.customerRepository = customerRepository;
		this.engagementRepository = engagementRepository;
		this.noteRepository = noteRepository;
		this.contactRepository = contactRepository;
		this.sourceObjectRepository = sourceObjectRepository;
		this.technicalLogService = technicalLogService;
	}

	/**
	 * @param  customer the customer, locked
	 * @return          true if the customer has nothing that keeps it: no engagement, no note, no contact person from REST
	 *                  and no {@code CUSTOMER} data
	 */
	public boolean isUnused(final CustomerEntity customer) {
		return !engagementRepository.existsByCustomerId(customer.getId())
			&& !noteRepository.existsByCustomerId(customer.getId())
			&& !contactRepository.existsByCustomerIdAndSource(customer.getId(), REST)
			&& !sourceObjectRepository.existsByMunicipalityIdAndObjectTypeAndObjectIdAndDeletedFalse(customer.getMunicipalityId(), ObjectType.CUSTOMER,
				customer.getPartyId());
	}

	/**
	 * Deletes contact rows of deleted persons, and logs {@code CONTACT_REMOVED} once per customer that loses rows and
	 * source of the rows, without the object or the caller.
	 *
	 * @param context        the context of the change that deletes the persons
	 * @param municipalityId the municipality of the customers that lose the rows
	 * @param rows           the rows
	 */
	public void removeContactRows(final LogContext context, final String municipalityId, final Collection<ContactRow> rows) {
		if (rows.isEmpty()) {
			return;
		}
		final var removed = new TreeMap<String, Map<String, String>>();
		rows.forEach(row -> removed.computeIfAbsent(row.getCustomerId(), id -> new LinkedHashMap<>()).put(row.getSource(), row.getCustomerPartyId()));
		removed.forEach((customerId, sources) -> sources.forEach((source, partyId) -> technicalLogService.log(context.forContactRemoved(source), customerId,
			municipalityId, partyId, CONTACT_REMOVED, null)));
		contactRepository.deleteAllByIdIn(rows.stream().map(ContactRow::getId).toList());
	}

	/**
	 * Logs {@code CUSTOMER_DELETED} for each customer and deletes them with one statement. The database's cascade deletes
	 * the rows they own. Is called last in the transaction, since the persistence context is cleared, so that a change
	 * to a loaded entity after the call is never written.
	 *
	 * @param context   the context of the change that deletes the customers
	 * @param customers the customers, locked
	 */
	public void delete(final LogContext context, final List<CustomerEntity> customers) {
		if (customers.isEmpty()) {
			return;
		}
		customers.forEach(customer -> technicalLogService.log(context, customer, CUSTOMER_DELETED));
		customerRepository.deleteAllByIdIn(customers.stream().map(CustomerEntity::getId).toList());
	}
}
