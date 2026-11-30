package se.sundsvall.partyoverview.api.message.model;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "The type of an address. The source maps its own address types to these values and leaves out addresses of any other type",
	enumAsRef = true)
public enum AddressType {
	POSTAL_ADDRESS,
	VISITING_ADDRESS,
	INVOICE_ADDRESS
}
