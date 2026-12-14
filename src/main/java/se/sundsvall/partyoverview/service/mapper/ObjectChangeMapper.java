package se.sundsvall.partyoverview.service.mapper;

import generated.se.sundsvall.partyoverview.Address;
import generated.se.sundsvall.partyoverview.ContactChannel;
import generated.se.sundsvall.partyoverview.ObjectDetails;
import generated.se.sundsvall.partyoverview.ObjectMessage;
import generated.se.sundsvall.partyoverview.Party;
import generated.se.sundsvall.partyoverview.PerformedBy;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;
import org.apache.commons.lang3.StringUtils;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.AddressType;
import se.sundsvall.partyoverview.integration.db.model.ChannelEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ChannelType;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.Operation;
import se.sundsvall.partyoverview.integration.db.model.PartyType;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.service.model.Activity;
import se.sundsvall.partyoverview.service.model.ObjectChange;
import se.sundsvall.partyoverview.service.model.PartyChange;

import static java.util.Objects.requireNonNullElse;
import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.stripToNull;

/**
 * Maps a validated object message to the change the service applies.
 */
public final class ObjectChangeMapper {

	private ObjectChangeMapper() {}

	/**
	 * Maps the message. The values are normalized as the service stores them: names, addresses, channel values and roles
	 * are trimmed, empty values are left out, and an address or a channel that occurs more than once in a party is kept
	 * once.
	 *
	 * @param  source    the source the message came from
	 * @param  messageId the message's {@code message-id}
	 * @param  requestId the request-id the message is handled with, or null
	 * @param  message   a message that is valid by the message contract
	 * @return           the change
	 */
	public static ObjectChange toObjectChange(final String source, final String messageId, final String requestId, final ObjectMessage message) {
		final var details = Optional.ofNullable(message.getObject());
		return new ObjectChange(
			source,
			messageId,
			requestId,
			Operation.valueOf(message.getOperation().name()),
			ObjectType.valueOf(message.getObjectType().name()),
			message.getMunicipalityId(),
			message.getNamespace(),
			message.getObjectId(),
			message.getVersion(),
			message.getSourceModified(),
			details.map(ObjectDetails::getReference).orElse(null),
			details.map(ObjectDetails::getTitle).orElse(null),
			details.map(ObjectDetails::getCategory).orElse(null),
			details.map(ObjectDetails::getStatus).orElse(null),
			details.map(ObjectDetails::getValidFrom).orElse(null),
			details.map(ObjectDetails::getValidTo).orElse(null),
			details.map(ObjectDetails::getSourceCreated).orElse(null),
			elements(message.getActivities()).map(ObjectChangeMapper::toActivity).toList(),
			elements(message.getParties()).map(ObjectChangeMapper::toPartyChange).toList());
	}

	/**
	 * A blank legalId counts as a missing one, and a legalId is only kept when the party has no partyId, since it is
	 * only used then.
	 */
	static PartyChange toPartyChange(final Party party) {
		final var partyId = party.getPartyId();
		return new PartyChange(
			partyId == null ? null : partyId.toString().toLowerCase(Locale.ROOT),
			partyId != null || isBlank(party.getLegalId()) ? null : party.getLegalId(),
			Optional.ofNullable(party.getPartyType()).map(partyType -> PartyType.valueOf(partyType.name())).orElse(null),
			elements(party.getRoles()).map(String::strip).toList(),
			stripToNull(party.getName()),
			toAddresses(party.getAddresses()),
			toChannels(party.getContactChannels()),
			Optional.ofNullable(party.getProtection()).map(protection -> ProtectionLevel.valueOf(protection.name())).orElse(null));
	}

	private static Activity toActivity(final generated.se.sundsvall.partyoverview.Activity activity) {
		final var performedBy = Optional.ofNullable(activity.getPerformedBy());
		return new Activity(
			activity.getType().strip(),
			stripToNull(activity.getDescription()),
			performedBy.map(PerformedBy::getType).map(StringUtils::stripToNull).orElse(null),
			performedBy.map(PerformedBy::getValue).map(StringUtils::stripToNull).orElse(null),
			activity.getOccurredAt());
	}

	/**
	 * The fields are trimmed and an empty field becomes null. An address whose fields are all empty is left out, and an
	 * address that occurs more than once is kept once, in the order of the message.
	 */
	private static List<AddressEmbeddable> toAddresses(final List<Address> addresses) {
		return elements(addresses)
			.map(address -> AddressEmbeddable.create()
				.withAddressType(AddressType.valueOf(address.getType().name()))
				.withCareOf(stripToNull(address.getCareOf()))
				.withStreet(stripToNull(address.getStreet()))
				.withPostalCode(stripToNull(address.getPostalCode()))
				.withCity(stripToNull(address.getCity()))
				.withCountry(stripToNull(address.getCountry())))
			.filter(ObjectChangeMapper::hasAnyField)
			.distinct()
			.toList();
	}

	private static boolean hasAnyField(final AddressEmbeddable address) {
		return Stream.<Function<AddressEmbeddable, String>>of(AddressEmbeddable::getCareOf, AddressEmbeddable::getStreet, AddressEmbeddable::getPostalCode,
			AddressEmbeddable::getCity, AddressEmbeddable::getCountry)
			.map(field -> field.apply(address))
			.anyMatch(Objects::nonNull);
	}

	/**
	 * The values are trimmed and an empty value is left out. A channel with the same type and value is kept once, in the
	 * order of the message. Values that differ only in case are two channels.
	 */
	private static List<ChannelEmbeddable> toChannels(final List<ContactChannel> channels) {
		return elements(channels)
			.map(channel -> ChannelEmbeddable.create()
				.withType(ChannelType.valueOf(channel.getType().name()))
				.withValue(stripToNull(channel.getValue())))
			.filter(channel -> channel.getValue() != null)
			.distinct()
			.toList();
	}

	private static <T> Stream<T> elements(final List<T> list) {
		return requireNonNullElse(list, List.<T>of()).stream().filter(Objects::nonNull);
	}
}
