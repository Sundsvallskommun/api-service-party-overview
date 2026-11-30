package se.sundsvall.partyoverview.api.message.model;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "The type of a contact channel. The source maps its own channel types to these values and leaves out channels of any other type",
	enumAsRef = true)
public enum ContactChannelType {
	EMAIL,
	PHONE
}
