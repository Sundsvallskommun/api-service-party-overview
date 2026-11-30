package se.sundsvall.partyoverview.api.message.model;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "The type of the object. A CUSTOMER message carries what the source knows about one customer, not an object the customer is engaged in. A CONTACT_SETTING message carries a contact setting in ContactSettings",
	enumAsRef = true)
public enum ObjectType {
	ERRAND,
	ASSET,
	CONTRACT,
	CUSTOMER,
	CONTACT_SETTING
}
