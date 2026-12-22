package se.sundsvall.partyoverview.service.mapper;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import se.sundsvall.partyoverview.api.model.ContactChannel;
import se.sundsvall.partyoverview.api.model.ContactPerson;
import se.sundsvall.partyoverview.integration.db.model.ChannelEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ChannelType;
import se.sundsvall.partyoverview.integration.db.model.ContactEntity;
import se.sundsvall.partyoverview.integration.util.PhoneNumberUtil;
import se.sundsvall.partyoverview.service.model.ContactLevel;

import static java.util.Comparator.comparing;
import static se.sundsvall.partyoverview.integration.db.model.ChannelType.PHONE;
import static se.sundsvall.partyoverview.service.mapper.AddressMapper.toAddress;

public final class ContactMapper {

	private static final Comparator<ChannelEmbeddable> CHANNEL_ORDER = comparing(ChannelEmbeddable::getType)
		.thenComparing(ChannelEmbeddable::getValue);

	private ContactMapper() {}

	/**
	 * Gives the channels of the rows sorted by type and value, each once. A channel with the same type and value as an
	 * earlier one is left out, and phone numbers are compared in the form of {@link PhoneNumberUtil}, so that
	 * {@code 070-123 45 67} and {@code 0701234567} are shown once. A phone number without digits is compared as it is.
	 *
	 * @param  rows the contact rows
	 * @return      the channels
	 */
	public static List<ContactChannel> toContactChannels(final Collection<ContactEntity> rows) {
		final var channels = new LinkedHashMap<ChannelKey, ChannelEmbeddable>();
		rows.stream()
			.flatMap(row -> row.getChannels().stream())
			.sorted(CHANNEL_ORDER)
			.forEach(channel -> channels.putIfAbsent(ChannelKey.of(channel), channel));
		return channels.values().stream()
			.map(channel -> ContactChannel.create()
				.withType(channel.getType().name())
				.withValue(channel.getValue()))
			.toList();
	}

	/**
	 * @param  row   a contact person's row
	 * @param  level the contact person's protection
	 * @return       the contact person
	 */
	public static ContactPerson toContactPerson(final ContactEntity row, final ContactLevel level) {
		return ContactPerson.create()
			.withNamespace(row.getNamespace())
			.withName(row.getName())
			.withRole(row.getRole())
			.withContactChannels(toContactChannels(List.of(row)))
			.withAddress(toAddress(row.getAddress()))
			.withProtectionLevel(level.level().name())
			.withClassified(level.classified())
			.withProtectedNr(level.protectedNr());
	}

	private record ChannelKey(ChannelType type, String value) {

		private static ChannelKey of(final ChannelEmbeddable channel) {
			if (channel.getType() == PHONE) {
				final var digits = PhoneNumberUtil.normalize(channel.getValue());
				if (!digits.isEmpty()) {
					return new ChannelKey(PHONE, digits);
				}
			}
			return new ChannelKey(channel.getType(), channel.getValue());
		}
	}
}
