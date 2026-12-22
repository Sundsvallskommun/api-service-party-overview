package se.sundsvall.partyoverview.service.search;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.partyoverview.api.model.Address;
import se.sundsvall.partyoverview.api.model.CustomerSearchHit;
import se.sundsvall.partyoverview.integration.db.CustomerAddressRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.AddressType;
import se.sundsvall.partyoverview.integration.db.model.CustomerAddressEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.PartyType;
import se.sundsvall.partyoverview.integration.db.model.RegistryPersonEntity;
import se.sundsvall.partyoverview.service.customer.ContactReader;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POSTAL_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.VISITING_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;

@ExtendWith(MockitoExtension.class)
class CustomerSearchHitReaderTest {

	private static final String MUNICIPALITY_ID = "2281";

	@Mock
	private CustomerRepository customerRepository;

	@Mock
	private CustomerAddressRepository customerAddressRepository;

	@Mock
	private RegistryPersonRepository registryPersonRepository;

	@Mock
	private ContactReader contactReader;

	@InjectMocks
	private CustomerSearchHitReader reader;

	@Test
	void theHitsHaveTheDatabasesValuesInTheOrderOfTheIds() {
		final var anna = customer("c1", "Anna Andersson").withProtectionLevel(SECRECY_MARKING).withRegistryPartyId("p1");
		final var company = customer("c2", "Företaget AB").withPartyType(PartyType.ENTERPRISE);
		// c3 has been deleted since it was indexed
		when(customerRepository.findAllById(List.of("c2", "c3", "c1"))).thenReturn(List.of(anna, company));
		when(registryPersonRepository.findByPartyIdIn(Set.of("p1"))).thenReturn(List.of(RegistryPersonEntity.create().withPartyId("p1").withClassified("J").withProtectedNr("N")));
		when(customerAddressRepository.findByCustomerIdInOrderByAddressStreetAscIdAsc(List.of("c2", "c1"))).thenReturn(List.of(
			address(anna, VISITING_ADDRESS, "Besöksgatan 2"),
			address(anna, POSTAL_ADDRESS, "Postgatan 1")));
		when(contactReader.findCustomersWithProtectedContacts(MUNICIPALITY_ID, List.of("c2", "c1"), List.of("BYGGR"))).thenReturn(Set.of("c2"));

		final var hits = reader.readHits(MUNICIPALITY_ID, List.of("c2", "c3", "c1"), List.of("BYGGR"));

		assertThat(hits).containsExactly(
			CustomerSearchHit.create()
				.withPartyId("party-c2")
				.withPartyType("ENTERPRISE")
				.withProtectionLevel("NONE")
				.withName("Företaget AB")
				.withAddresses(List.of())
				.withHasProtectedContacts(true),
			CustomerSearchHit.create()
				.withPartyId("party-c1")
				.withPartyType("PRIVATE")
				.withProtectionLevel("SECRECY_MARKING")
				.withClassified("J")
				.withProtectedNr("N")
				.withName("Anna Andersson")
				.withAddresses(List.of(Address.create().withType("POSTAL_ADDRESS").withStreet("Postgatan 1"),
					Address.create().withType("VISITING_ADDRESS").withStreet("Besöksgatan 2")))
				.withHasProtectedContacts(false));
	}

	@Test
	void customersWithoutAPersonReadNoPersons() {
		when(customerRepository.findAllById(List.of("c2"))).thenReturn(List.of(customer("c2", "Företaget AB").withPartyType(PartyType.ENTERPRISE)));

		assertThat(reader.readHits(MUNICIPALITY_ID, List.of("c2"), List.of())).extracting(CustomerSearchHit::getPartyId).containsExactly("party-c2");
		verifyNoInteractions(registryPersonRepository);
	}

	@Test
	void customersThatAreAllDeletedReadNoMore() {
		when(customerRepository.findAllById(List.of("c9"))).thenReturn(List.of());

		assertThat(reader.readHits(MUNICIPALITY_ID, List.of("c9"), List.of())).isEmpty();
		verifyNoInteractions(customerAddressRepository, registryPersonRepository, contactReader);
	}

	private static CustomerEntity customer(final String id, final String name) {
		return CustomerEntity.create()
			.withId(id)
			.withMunicipalityId(MUNICIPALITY_ID)
			.withPartyId("party-" + id)
			.withPartyType(PartyType.PRIVATE)
			.withName(name)
			.withProtectionLevel(NONE);
	}

	private static CustomerAddressEntity address(final CustomerEntity customer, final AddressType type, final String street) {
		return CustomerAddressEntity.create()
			.withCustomer(customer)
			.withAddress(AddressEmbeddable.create().withAddressType(type).withStreet(street));
	}
}
