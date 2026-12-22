package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The body of a change of a note, a JSON Merge Patch (RFC 7396), as the OpenAPI document describes it. The service
 * reads the patch as a JSON tree, since a missing member and null mean different things.
 *
 * @param subject the new subject, or null to clear it
 * @param body    the new text
 */
@Schema(description = """
	A JSON Merge Patch of a note (RFC 7396). A member that is missing is left as it is. Other members, such as namespace, \
	are ignored""")
public record NotePatch(

	@Schema(description = "The subject. null clears it", types = {
		"string", "null"
	}, examples = "Samtal om bygglov", maxLength = 255) String subject,

	@Schema(description = "The text. It cannot be cleared, so null or an empty text gives 400",
		examples = "Kunden ringde och frågade om sin ansökan.",
		maxLength = 10_000) String body) {
}
