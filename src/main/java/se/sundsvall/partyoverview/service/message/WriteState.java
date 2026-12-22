package se.sundsvall.partyoverview.service.message;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementEntity;
import se.sundsvall.partyoverview.service.message.PreparedMessage.CustomerParty;
import se.sundsvall.partyoverview.service.model.LogContext;
import se.sundsvall.partyoverview.service.model.ObjectChange;

/**
 * What the write of one message has locked, created and removed so far. Is used by one transaction and never shared.
 */
final class WriteState {

	private final PreparedMessage prepared;
	private final LogContext context;
	/** The locked customers, in the order they were locked */
	private final List<CustomerEntity> lockedCustomers = new ArrayList<>();
	/** The message's customer parties, by partyId */
	private final Map<String, CustomerEntity> partyCustomers = new LinkedHashMap<>();
	/** The customers that this write created, by id */
	private final Map<String, CustomerParty> createdCustomers = new LinkedHashMap<>();
	/** The ids of the customers that the message is about: its customer parties and those with an engagement */
	private final Set<String> concernedCustomerIds = new HashSet<>();
	/** The customers whose engagement in the object is removed */
	private final List<CustomerEntity> customersLosingEngagement = new ArrayList<>();
	/** The persons that the written contact rows point at */
	private final Set<String> contactRegistryPartyIds = new HashSet<>();

	WriteState(final PreparedMessage prepared) {
		this.prepared = prepared;
		this.context = LogContext.of(prepared.change());
	}

	PreparedMessage prepared() {
		return prepared;
	}

	ObjectChange change() {
		return prepared.change();
	}

	LogContext context() {
		return context;
	}

	void locked(final Collection<CustomerEntity> customers) {
		lockedCustomers.addAll(customers);
	}

	List<CustomerEntity> lockedCustomers() {
		return lockedCustomers;
	}

	/**
	 * Notes the locked customer of one of the message's customer parties.
	 */
	void party(final CustomerParty customerParty, final CustomerEntity customer) {
		partyCustomers.put(customerParty.party().partyId(), customer);
		concernedCustomerIds.add(customer.getId());
	}

	/**
	 * @return the locked customer of one of the message's customer parties
	 */
	CustomerEntity customerOf(final CustomerParty customerParty) {
		return partyCustomers.get(customerParty.party().partyId());
	}

	boolean isParty(final CustomerEntity customer) {
		return partyCustomers.containsKey(customer.getPartyId());
	}

	void created(final CustomerEntity customer, final CustomerParty customerParty) {
		createdCustomers.put(customer.getId(), customerParty);
	}

	boolean isCreated(final CustomerEntity customer) {
		return createdCustomers.containsKey(customer.getId());
	}

	Collection<CustomerParty> createdParties() {
		return createdCustomers.values();
	}

	/**
	 * Notes that the message is about the engagement's customer.
	 */
	void concerns(final EngagementEntity engagement) {
		concernedCustomerIds.add(engagement.getCustomer().getId());
	}

	/**
	 * @return the message's context for a customer that the message is about, and one without the object for another
	 *         customer
	 */
	LogContext contextOf(final CustomerEntity customer) {
		return concernedCustomerIds.contains(customer.getId()) ? context : context.withoutObject();
	}

	void lostEngagement(final CustomerEntity customer) {
		customersLosingEngagement.add(customer);
	}

	List<CustomerEntity> customersLosingEngagement() {
		return customersLosingEngagement;
	}

	void contactPointsAt(final String registryPartyId) {
		contactRegistryPartyIds.add(registryPartyId);
	}

	Set<String> contactRegistryPartyIds() {
		return contactRegistryPartyIds;
	}
}
