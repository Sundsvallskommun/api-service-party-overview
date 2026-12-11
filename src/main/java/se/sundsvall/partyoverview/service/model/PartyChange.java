package se.sundsvall.partyoverview.service.model;

import java.util.List;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ChannelEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.PartyType;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;

/**
 * A party of an object message, with its values as the service stores them. The legalId is only kept in memory, to
 * look up the partyId, and is never written by {@link #toString()}, nor are the party's personal data.
 *
 * @param partyId    the partyId in lower case, or null
 * @param legalId    the personal identity number or organization number, or null when it is missing or blank, or the
 *                   message gave the party a partyId
 * @param partyType  the party type, or null
 * @param roles      the role codes, trimmed and in the message's order, so that a blank role is the empty role
 * @param name       the name, trimmed, or null when it is missing or blank
 * @param addresses  the addresses, with their fields trimmed and empty fields as null, without the addresses whose
 *                   fields are all empty, and each address once
 * @param channels   the contact channels, with their values trimmed, without the empty ones, and each channel once
 * @param protection {@code SECRECY_MARKING} or {@code PROTECTED_REGISTRATION} when the source states that the party
 *                   has protected personal data, or null
 */
public record PartyChange(String partyId, String legalId, PartyType partyType, List<String> roles, String name, List<AddressEmbeddable> addresses,
	List<ChannelEmbeddable> channels, ProtectionLevel protection) {

	public PartyChange {
		roles = List.copyOf(roles);
		addresses = List.copyOf(addresses);
		channels = List.copyOf(channels);
	}

	/**
	 * @param  mappedPartyId the partyId that the legalId was mapped to
	 * @return               the party with the partyId
	 */
	public PartyChange withPartyId(final String mappedPartyId) {
		return new PartyChange(mappedPartyId, legalId, partyType, roles, name, addresses, channels, protection);
	}

	@Override
	public String toString() {
		return "PartyChange{partyType=" + partyType + ", roles=" + roles + ", protection=" + protection + '}';
	}
}
