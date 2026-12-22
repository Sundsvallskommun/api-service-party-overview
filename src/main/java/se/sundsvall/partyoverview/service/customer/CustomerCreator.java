package se.sundsvall.partyoverview.service.customer;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.PartyType;
import se.sundsvall.partyoverview.service.model.LockKey;
import se.sundsvall.partyoverview.service.model.LogContext;
import se.sundsvall.partyoverview.service.model.NewCustomer;
import se.sundsvall.partyoverview.service.technicallog.TechnicalLogWriter;

import static org.springframework.transaction.annotation.Propagation.MANDATORY;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CUSTOMER_CREATED;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;

/**
 * Creates the customer of a message or of a write over REST. Must be called in the transaction of the write.
 */
@Component
@Transactional(propagation = MANDATORY)
public class CustomerCreator {

	private final CustomerRepository customerRepository;
	private final TechnicalLogWriter technicalLogWriter;

	public CustomerCreator(final CustomerRepository customerRepository, final TechnicalLogWriter technicalLogWriter) {
		this.customerRepository = customerRepository;
		this.technicalLogWriter = technicalLogWriter;
	}

	/**
	 * Creates a customer without name and addresses, with the level {@code UNKNOWN} until it is calculated, and logs
	 * {@code CUSTOMER_CREATED}. The row is flushed, so that a customer that another transaction has created since gives a
	 * duplicate key here.
	 *
	 * @param  key         the customer's municipality and partyId
	 * @param  partyType   the customer's party type
	 * @param  newCustomer what was looked up for the customer, or null when it existed when its write was prepared
	 * @param  context     the context of the write
	 * @return             the customer
	 */
	public CustomerEntity create(final LockKey key, final PartyType partyType, final NewCustomer newCustomer, final LogContext context) {
		final var origin = newCustomer != null ? newCustomer : NewCustomer.withoutAnswers(key.partyId(), partyType);
		final var customer = CustomerEntity.create()
			.withMunicipalityId(key.municipalityId())
			.withPartyId(key.partyId())
			.withPartyType(partyType)
			.withProtectionLevel(UNKNOWN)
			.withRegistryPartyId(origin.registryPartyId())
			.withRegistryPartyUnknown(origin.registryPartyUnknown());
		customerRepository.saveAndFlush(customer);
		technicalLogWriter.log(context, customer, CUSTOMER_CREATED);
		return customer;
	}
}
