package se.sundsvall.partyoverview.integration.legalentity.model;

import java.util.List;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;

/**
 * One of a company's workplaces.
 *
 * @param cfarNumber       the CFAR number
 * @param name             the name
 * @param mainWorkplace    true for the main workplace
 * @param addresses        the postal address and the visiting address, each when it is not empty
 * @param phoneNumber      the phone number
 * @param employeeSizeCode the size class for the number of employees, e.g. {@code 7}
 * @param employeeSizeName the size class's name, e.g. "100–199 anställda"
 * @param sniCodes         the SNI codes, in LegalEntity's order, without the codes that are empty
 */
public record Workplace(String cfarNumber, String name, boolean mainWorkplace, List<AddressEmbeddable> addresses, String phoneNumber, String employeeSizeCode,
	String employeeSizeName, List<SniCode> sniCodes) {

	public Workplace {
		addresses = List.copyOf(addresses);
		sniCodes = List.copyOf(sniCodes);
	}
}
