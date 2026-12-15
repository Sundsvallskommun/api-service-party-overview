package se.sundsvall.partyoverview.service.mapper;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import se.sundsvall.partyoverview.api.model.Address;
import se.sundsvall.partyoverview.api.model.ContactChannel;
import se.sundsvall.partyoverview.api.model.ContactPerson;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ChannelEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ChannelType;
import se.sundsvall.partyoverview.integration.db.model.ContactEntity;
import se.sundsvall.partyoverview.service.model.ContactLevel;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POSTAL_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.ChannelType.EMAIL;
import static se.sundsvall.partyoverview.integration.db.model.ChannelType.PHONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;

class ContactMapperTest {

	@Test
	void toContactChannelsShowsEachChannelOnce() {
		final var rows = List.of(
			row(channel(PHONE, "070-123 45 67"), channel(EMAIL, "b@example.com")),
			row(channel(PHONE, "0701234567"), channel(PHONE, "+46 70 123 45 67"), channel(EMAIL, "a@example.com")),
			row(channel(EMAIL, "b@example.com"), channel(PHONE, "060-19 10 00")));

		assertThat(ContactMapper.toContactChannels(rows)).containsExactly(
			contactChannel("EMAIL", "a@example.com"),
			contactChannel("EMAIL", "b@example.com"),
			contactChannel("PHONE", "+46 70 123 45 67"),
			contactChannel("PHONE", "060-19 10 00"));
	}

	@Test
	void toContactChannelsComparesAPhoneNumberWithoutDigitsAsItIs() {
		final var rows = List.of(row(channel(PHONE, "unknown"), channel(PHONE, "Unknown"), channel(EMAIL, "0701234567"), channel(PHONE, "0701234567")));

		assertThat(ContactMapper.toContactChannels(rows)).containsExactly(
			contactChannel("EMAIL", "0701234567"),
			contactChannel("PHONE", "0701234567"),
			contactChannel("PHONE", "Unknown"),
			contactChannel("PHONE", "unknown"));
	}

	@Test
	void toContactPerson() {
		final var row = ContactEntity.create()
			.withNamespace("CONTACTCENTER")
			.withName("Anna Andersson")
			.withRole("styrelseledamot")
			.withAddress(AddressEmbeddable.create().withAddressType(POSTAL_ADDRESS).withStreet("Storgatan 1").withPostalCode("85230").withCity("Sundsvall"))
			.withChannels(Set.of(channel(PHONE, "070-123 45 67"), channel(PHONE, "0701234567")));

		assertThat(ContactMapper.toContactPerson(row, new ContactLevel(SECRECY_MARKING, "J", null))).isEqualTo(ContactPerson.create()
			.withNamespace("CONTACTCENTER")
			.withName("Anna Andersson")
			.withRole("styrelseledamot")
			.withContactChannels(List.of(contactChannel("PHONE", "070-123 45 67")))
			.withAddress(Address.create().withType("POSTAL_ADDRESS").withStreet("Storgatan 1").withPostalCode("85230").withCity("Sundsvall"))
			.withProtectionLevel("SECRECY_MARKING")
			.withClassified("J"));
	}

	private static ContactEntity row(final ChannelEmbeddable... channels) {
		return ContactEntity.create().withChannels(Set.of(channels));
	}

	private static ChannelEmbeddable channel(final ChannelType type, final String value) {
		return ChannelEmbeddable.create().withType(type).withValue(value);
	}

	private static ContactChannel contactChannel(final String type, final String value) {
		return ContactChannel.create().withType(type).withValue(value);
	}
}
