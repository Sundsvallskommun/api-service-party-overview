package se.sundsvall.partyoverview.integration.legalentity.model;

/**
 * One of a company's officers, from LegalEntity's engagements call. The number is only kept in memory, to look up the
 * officer's partyId, and is never stored, logged or written by {@link #toString()}.
 *
 * @param name         the name
 * @param function     the descriptions in {@code relations[]}, in LegalEntity's order and separated by commas, e.g.
 *                     "Styrelseledamot, Verkställande direktör"
 * @param identityCode the officer's personal identity number or organization number, {@code identity.code}
 * @param identityType LegalEntity's {@code identity.type}, which tells which kind of number it is
 */
public record Officer(String name, String function, String identityCode, String identityType) {

	@Override
	public String toString() {
		return "Officer{name='" + name + "', function='" + function + "', identityType='" + identityType + "'}";
	}
}
