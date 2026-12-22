package se.sundsvall.partyoverview.service.mapper;

import java.util.List;
import org.junit.jupiter.api.Test;
import se.sundsvall.partyoverview.api.model.Address;
import se.sundsvall.partyoverview.api.model.ContactChannel;
import se.sundsvall.partyoverview.api.model.ContactPerson;
import se.sundsvall.partyoverview.api.model.Customer;
import se.sundsvall.partyoverview.api.model.CustomerSearchHit;
import se.sundsvall.partyoverview.api.model.EnterpriseProfile;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.RegistryPersonEntity;
import se.sundsvall.partyoverview.service.model.Contacts;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.ENTERPRISE;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.PROTECTED_REGISTRATION;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;

class CustomerMapperTest {

	private static final String PARTY_ID = "81471222-5798-11e9-ae24-57fa13b361e1";

	@Test
	void toCustomer() {
		final var customer = CustomerEntity.create()
			.withPartyId(PARTY_ID)
			.withPartyType(PRIVATE)
			.withName("Anna Andersson")
			.withProtectionLevel(PROTECTED_REGISTRATION);
		final var person = RegistryPersonEntity.create().withClassified("J").withProtectedNr("J");
		final var addresses = List.of(Address.create().withType("POSTAL_ADDRESS"));
		final var channels = List.of(ContactChannel.create().withType("PHONE").withValue("0701234567"));
		final var contactPersons = List.of(ContactPerson.create().withName("Bo Berg"));

		assertThat(CustomerMapper.toCustomer(customer, person, addresses, new Contacts(channels, contactPersons), null)).isEqualTo(Customer.create()
			.withPartyId(PARTY_ID)
			.withPartyType("PRIVATE")
			.withProtectionLevel("PROTECTED_REGISTRATION")
			.withClassified("J")
			.withProtectedNr("J")
			.withName("Anna Andersson")
			.withAddresses(addresses)
			.withContactChannels(channels)
			.withContactPersons(contactPersons));
	}

	@Test
	void toCustomerWithoutPerson() {
		final var customer = CustomerEntity.create()
			.withPartyId(PARTY_ID)
			.withPartyType(ENTERPRISE)
			.withProtectionLevel(UNKNOWN);
		final var profile = EnterpriseProfile.create().withCompanyForm("Aktiebolag");

		final var result = CustomerMapper.toCustomer(customer, null, List.of(), Contacts.none(), profile);

		assertThat(result.getPartyType()).isEqualTo("ENTERPRISE");
		assertThat(result.getProtectionLevel()).isEqualTo("UNKNOWN");
		assertThat(result.getClassified()).isNull();
		assertThat(result.getProtectedNr()).isNull();
		assertThat(result.getAddresses()).isEmpty();
		assertThat(result.getContactChannels()).isEmpty();
		assertThat(result.getContactPersons()).isEmpty();
		assertThat(result.getEnterpriseProfile()).isSameAs(profile);
	}

	@Test
	void toCustomerSearchHit() {
		final var customer = CustomerEntity.create()
			.withPartyId(PARTY_ID)
			.withPartyType(PRIVATE)
			.withName("Anna Andersson")
			.withProtectionLevel(PROTECTED_REGISTRATION);
		final var person = RegistryPersonEntity.create().withClassified("J").withProtectedNr("N");
		final var addresses = List.of(Address.create().withType("POSTAL_ADDRESS"));

		assertThat(CustomerMapper.toCustomerSearchHit(customer, person, addresses, true)).isEqualTo(CustomerSearchHit.create()
			.withPartyId(PARTY_ID)
			.withPartyType("PRIVATE")
			.withProtectionLevel("PROTECTED_REGISTRATION")
			.withClassified("J")
			.withProtectedNr("N")
			.withName("Anna Andersson")
			.withAddresses(addresses)
			.withHasProtectedContacts(true));
	}

	@Test
	void toCustomerSearchHitWithoutPerson() {
		final var customer = CustomerEntity.create()
			.withPartyId(PARTY_ID)
			.withPartyType(ENTERPRISE)
			.withName("Företaget AB")
			.withProtectionLevel(UNKNOWN);

		final var result = CustomerMapper.toCustomerSearchHit(customer, null, List.of(), false);

		assertThat(result.getPartyType()).isEqualTo("ENTERPRISE");
		assertThat(result.getProtectionLevel()).isEqualTo("UNKNOWN");
		assertThat(result.getClassified()).isNull();
		assertThat(result.getProtectedNr()).isNull();
		assertThat(result.getAddresses()).isEmpty();
		assertThat(result.isHasProtectedContacts()).isFalse();
	}
}
