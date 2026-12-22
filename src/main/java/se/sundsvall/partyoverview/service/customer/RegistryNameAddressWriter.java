package se.sundsvall.partyoverview.service.customer;

import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.partyoverview.integration.citizen.model.Citizen;
import se.sundsvall.partyoverview.integration.db.CustomerAddressRepository;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.CustomerAddressEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity;
import se.sundsvall.partyoverview.service.model.ResolvedParty;
import se.sundsvall.partyoverview.service.model.ResolvedParty.EnterpriseParty;
import se.sundsvall.partyoverview.service.model.ResolvedParty.PrivateParty;
import se.sundsvall.partyoverview.service.util.ColumnValueUtil;

import static java.time.ZoneId.systemDefault;
import static org.springframework.transaction.annotation.Propagation.MANDATORY;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.CITIZEN_TYPES;
import static se.sundsvall.partyoverview.service.util.ColumnValueUtil.fit;

/**
 * Writes the name and the addresses that Citizen and LegalEntity have for customers, fitted to their columns.
 * <p>
 * A name or an address that is written sets {@code name_address_source_modified} to the current time. An answer with
 * neither leaves the customer as it is, so that a source's message, or the nightly check, can still fill it in. Must be
 * called in a transaction that has locked the customer.
 */
@Component
@Transactional(propagation = MANDATORY)
public class RegistryNameAddressWriter {

	private static final int NAME_MAX_LENGTH = 255;

	private final CustomerAddressRepository customerAddressRepository;

	public RegistryNameAddressWriter(final CustomerAddressRepository customerAddressRepository) {
		this.customerAddressRepository = customerAddressRepository;
	}

	/**
	 * Gives a customer that the transaction has created its name and addresses.
	 *
	 * @param customer the customer, which has no addresses
	 * @param party    Citizen's or LegalEntity's answer
	 */
	public void writeNew(final CustomerEntity customer, final ResolvedParty party) {
		switch (party) {
			case final PrivateParty person -> write(customer, person.citizen().name(), fitted(person.citizen().addresses()), () -> {});
			case final EnterpriseParty company -> write(customer, company.legalEntity().name(), fitted(company.legalEntity().addresses()), () -> {});
		}
	}

	/**
	 * Gives a company the name and the addresses from LegalEntity, which replace any addresses from the sources.
	 *
	 * @param  customer    the company
	 * @param  legalEntity LegalEntity's answer
	 * @return             true if they were written, and false when LegalEntity has neither
	 */
	public boolean fill(final CustomerEntity customer, final LegalEntity legalEntity) {
		return write(customer, legalEntity.name(), fitted(legalEntity.addresses()),
			() -> customerAddressRepository.deleteAllByCustomerIdExceptTypes(customer.getId(), CITIZEN_TYPES));
	}

	/**
	 * Gives a person the name and the address from Citizen, which replaces the customer's address from Citizen.
	 *
	 * @param  customer the person
	 * @param  citizen  Citizen's answer
	 * @return          true if they were written, and false when Citizen has neither
	 */
	public boolean fill(final CustomerEntity customer, final Citizen citizen) {
		return write(customer, citizen.name(), fitted(citizen.addresses()), () -> deleteCitizenAddresses(customer));
	}

	/**
	 * Replaces a person's address from Citizen when it differs from Citizen's answer. A person without an address loses
	 * the customer's. The name, the addresses from the sources and {@code name_address_source_modified} are left as they
	 * are.
	 *
	 * @param  customer the person
	 * @param  citizen  Citizen's answer
	 * @return          true if the address differed
	 */
	public boolean updateCitizenAddress(final CustomerEntity customer, final Citizen citizen) {
		final var addresses = fitted(citizen.addresses());
		final var stored = customerAddressRepository.findByCustomerIdOrderByAddressStreetAscIdAsc(customer.getId()).stream()
			.map(CustomerAddressEntity::getAddress)
			.filter(address -> CITIZEN_TYPES.contains(address.getAddressType()))
			.toList();
		if (stored.size() == addresses.size() && new HashSet<>(stored).equals(new HashSet<>(addresses))) {
			return false;
		}
		deleteCitizenAddresses(customer);
		saveAddresses(customer, addresses);
		return true;
	}

	private boolean write(final CustomerEntity customer, final String name, final List<AddressEmbeddable> addresses, final Runnable deleteReplaced) {
		if (name == null && addresses.isEmpty()) {
			return false;
		}
		customer.setName(fit(name, NAME_MAX_LENGTH));
		customer.setNameAddressSourceModified(OffsetDateTime.now(systemDefault()));
		deleteReplaced.run();
		saveAddresses(customer, addresses);
		return true;
	}

	private void deleteCitizenAddresses(final CustomerEntity customer) {
		customerAddressRepository.deleteAllByCustomerIdAndTypes(customer.getId(), CITIZEN_TYPES);
	}

	private void saveAddresses(final CustomerEntity customer, final List<AddressEmbeddable> addresses) {
		customerAddressRepository.saveAll(addresses.stream()
			.map(address -> CustomerAddressEntity.create().withCustomer(customer).withAddress(address))
			.toList());
	}

	/**
	 * The addresses as they are stored, so that they compare equal to the stored ones when nothing has changed.
	 */
	private static List<AddressEmbeddable> fitted(final List<AddressEmbeddable> addresses) {
		return addresses.stream().map(ColumnValueUtil::fitAddress).distinct().toList();
	}
}
