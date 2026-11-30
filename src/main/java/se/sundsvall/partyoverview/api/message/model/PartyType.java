package se.sundsvall.partyoverview.api.message.model;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Whether the party is a person or an enterprise. A sole trader is an ENTERPRISE", enumAsRef = true)
public enum PartyType {
	PRIVATE,
	ENTERPRISE
}
