package se.sundsvall.partyoverview.service.util;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ChannelEmbeddable;

/**
 * Copies a party's addresses and channels, so that every row that they are written on has instances of its own.
 */
public final class EmbeddableCopyUtil {

	private EmbeddableCopyUtil() {}

	public static AddressEmbeddable copyOf(final AddressEmbeddable address) {
		return AddressEmbeddable.create()
			.withAddressType(address.getAddressType())
			.withCareOf(address.getCareOf())
			.withStreet(address.getStreet())
			.withPostalCode(address.getPostalCode())
			.withCity(address.getCity())
			.withCountry(address.getCountry());
	}

	public static Set<ChannelEmbeddable> copyOf(final List<ChannelEmbeddable> channels) {
		final var copy = new LinkedHashSet<ChannelEmbeddable>();
		channels.forEach(channel -> copy.add(ChannelEmbeddable.create().withType(channel.getType()).withValue(channel.getValue())));
		return copy;
	}
}
