package se.sundsvall.partyoverview.service.mapper;

import java.util.List;
import se.sundsvall.partyoverview.api.model.Address;
import se.sundsvall.partyoverview.api.model.Customer;
import se.sundsvall.partyoverview.api.model.CustomerSearchHit;
import se.sundsvall.partyoverview.api.model.EnterpriseProfile;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.RegistryPersonEntity;
import se.sundsvall.partyoverview.service.model.Contacts;

public final class CustomerMapper {

	private CustomerMapper() {}

	/**
	 * @param  customer          the customer
	 * @param  person            the row in {@code registry_person} of the person the customer points at, or null
	 * @param  addresses         the customer's addresses, in the order they are shown
	 * @param  contacts          the customer's own contact details
	 * @param  enterpriseProfile the company's profile, or null
	 * @return                   the customer
	 */
	public static Customer toCustomer(final CustomerEntity customer, final RegistryPersonEntity person, final List<Address> addresses, final Contacts contacts,
		final EnterpriseProfile enterpriseProfile) {
		return Customer.create()
			.withPartyId(customer.getPartyId())
			.withPartyType(customer.getPartyType().name())
			.withProtectionLevel(customer.getProtectionLevel().name())
			.withClassified(person == null ? null : person.getClassified())
			.withProtectedNr(person == null ? null : person.getProtectedNr())
			.withName(customer.getName())
			.withAddresses(addresses)
			.withContactChannels(contacts.contactChannels())
			.withContactPersons(contacts.contactPersons())
			.withEnterpriseProfile(enterpriseProfile);
	}

	/**
	 * @param  customer             the customer
	 * @param  person               the row in {@code registry_person} of the person the customer points at, or null
	 * @param  addresses            the customer's addresses, in the order they are shown
	 * @param  hasProtectedContacts whether a contact person of the customer, or of its engagements, is protected
	 * @return                      the customer as a search hit
	 */
	public static CustomerSearchHit toCustomerSearchHit(final CustomerEntity customer, final RegistryPersonEntity person, final List<Address> addresses,
		final boolean hasProtectedContacts) {
		return CustomerSearchHit.create()
			.withPartyId(customer.getPartyId())
			.withPartyType(customer.getPartyType().name())
			.withProtectionLevel(customer.getProtectionLevel().name())
			.withClassified(person == null ? null : person.getClassified())
			.withProtectedNr(person == null ? null : person.getProtectedNr())
			.withName(customer.getName())
			.withAddresses(addresses)
			.withHasProtectedContacts(hasProtectedContacts);
	}
}
