package se.sundsvall.partyoverview.service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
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

import static org.springframework.transaction.annotation.Propagation.MANDATORY;
import static se.sundsvall.partyoverview.integration.db.model.ContactSource.REST;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CONTACT_REMOVED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CUSTOMER_DELETED;

/**
 * Deletes customers and the contact rows of deleted persons at other customers, and writes the technical log for them
 * (§3.6). Is called in the transaction that has locked the customers, or that locks them through
 * {@link #deletePerson} or {@link #deleteIfUnused(LogContext, String, String)}.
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
	 * Deletes the customer automatically when it has nothing that keeps it (§3.6), with the person's contact rows from
	 * the sources' objects at other customers in the municipality. The rows of the officers from LegalEntity and of the
	 * contact persons from REST are kept, and so are the customer's tombstones in {@code source_object}. Is called last
	 * in the transaction, since the persistence context is cleared when the customer is deleted.
	 *
	 * @param  context  the context of the change, without an object
	 * @param  customer the customer, locked
	 * @return          true if the customer was deleted
	 */
	public boolean deleteIfUnused(final LogContext context, final CustomerEntity customer) {
		if (!isUnused(customer)) {
			return false;
		}
		removeContactRows(context, customer.getMunicipalityId(), contactRepository
			.findRowsByPartyIdAndCustomerMunicipalityIdAndCustomerPartyIdNotAndSourceNotIn(customer.getPartyId(), customer.getMunicipalityId(),
				customer.getPartyId(), ContactSource.ALL));
		delete(context, List.of(customer));
		return true;
	}

	/**
	 * Deletes a customer automatically, as {@link #deleteIfUnused(LogContext, CustomerEntity)} does, after locking every
	 * source's row for the customer in {@code source_object} and then the customer, as a deletion via REST does (§3.6).
	 * What keeps the customer is checked after the locks, so a customer that has just been given something is kept.
	 *
	 * @param  context        the context of the change, without an object
	 * @param  municipalityId the municipality
	 * @param  partyId        the customer's partyId
	 * @return                true if the customer was deleted, and false if it is kept or no longer exists
	 */
	public boolean deleteIfUnused(final LogContext context, final String municipalityId, final String partyId) {
		lockSourceObjects(municipalityId, partyId);
		return customerRepository.findForUpdateByMunicipalityIdAndPartyId(municipalityId, partyId)
			.map(customer -> deleteIfUnused(context, customer))
			.orElse(false);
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
	 * Deletes a person in a municipality as {@link #deletePerson(LogContext, String, String, List)} does, after locking
	 * every source's row for the customer in {@code source_object}, in the order of the message flow (§3.6).
	 *
	 * @param  context                            the context of the change that deletes the person
	 * @param  municipalityId                     the municipality
	 * @param  partyId                            the person's partyId
	 * @return                                    true if the person was a customer or had contact rows at other
	 *                                            customers, otherwise false, and then only the rows in
	 *                                            {@code source_object} have changed
	 * @throws PessimisticLockingFailureException if another source's row for the customer was committed after the rows
	 *                                            were locked, so that {@code DeadlockRetry} runs the transaction again
	 *                                            and locks that row too
	 */
	public boolean deletePerson(final LogContext context, final String municipalityId, final String partyId) {
		return deletePerson(context, municipalityId, partyId, lockSourceObjects(municipalityId, partyId));
	}

	/**
	 * Deletes a person in a municipality, as a {@code CUSTOMER DELETE} and a deletion over REST do (§3.6). The caller has
	 * locked every source's row for the customer in {@code source_object}, and this method then locks the customer. It
	 * deletes the person's contact rows at the other customers in the municipality, from every source, also when the
	 * person is no customer, makes every row in {@code source_object} a tombstone with its version, and last deletes the
	 * customer, if it exists. The sole traders that the person owns are other customers and are left as they are. Is
	 * called last in the transaction, since the persistence context is cleared when the customer is deleted.
	 *
	 * @param  context                            the context of the change that deletes the person
	 * @param  municipalityId                     the municipality
	 * @param  partyId                            the person's partyId
	 * @param  sourceObjects                      every source's row for the customer in {@code source_object}, locked,
	 *                                            and any row that this transaction has created
	 * @return                                    true if the person was a customer or had contact rows at other
	 *                                            customers, otherwise false, and then only the rows in
	 *                                            {@code source_object} have changed
	 * @throws PessimisticLockingFailureException if another source's row for the customer was committed after the rows
	 *                                            were locked, so that {@code DeadlockRetry} runs the transaction again
	 *                                            and locks that row too
	 */
	public boolean deletePerson(final LogContext context, final String municipalityId, final String partyId, final List<SourceObjectEntity> sourceObjects) {
		final var customer = customerRepository.findForUpdateByMunicipalityIdAndPartyId(municipalityId, partyId);
		if (sourceObjectRepository.countByMunicipalityIdAndObjectTypeAndObjectId(municipalityId, ObjectType.CUSTOMER, partyId) != sourceObjects.size()) {
			throw new PessimisticLockingFailureException("Another source's CUSTOMER row was committed while the customer was being deleted");
		}
		final var contactRows = contactRepository.findRowsByPartyIdAndCustomerMunicipalityIdAndCustomerPartyIdNot(partyId, municipalityId, partyId);
		removeContactRows(context, municipalityId, contactRows);
		sourceObjects.forEach(row -> row.setDeleted(true));
		customer.ifPresent(deleted -> delete(context, List.of(deleted)));
		return customer.isPresent() || !contactRows.isEmpty();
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

	/**
	 * Locks every source's row for the customer in {@code source_object}, in the order of the message flow, which locks
	 * them before the customer (§3.3).
	 */
	private List<SourceObjectEntity> lockSourceObjects(final String municipalityId, final String partyId) {
		return sourceObjectRepository.findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdOrderBySource(municipalityId, ObjectType.CUSTOMER, partyId);
	}
}
