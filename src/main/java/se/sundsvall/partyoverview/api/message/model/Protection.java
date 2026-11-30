package se.sundsvall.partyoverview.api.message.model;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Protected personal data that the source knows the party has. The source sends the party's data anyway", enumAsRef = true)
public enum Protection {
	SECRECY_MARKING,
	PROTECTED_REGISTRATION
}
