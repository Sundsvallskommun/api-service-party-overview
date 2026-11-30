package se.sundsvall.partyoverview.api.message.model;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * A party of the object, and what the source knows about it.
 *
 * @param partyId         the partyId of the party
 * @param legalId         the personal identity number or organization number, when the source has no partyId
 * @param partyType       whether the party is a person or an enterprise
 * @param roles           the role codes of the party in the source
 * @param name            the name to show
 * @param addresses       the addresses of the party
 * @param contactChannels the contact channels of the party
 * @param protection      protected personal data the source knows the party has
 */
@Schema(description = """
	A party of the object. partyType is required when partyId or legalId is set, except in a CONTACT_SETTING message. \
	A party with neither partyId nor legalId can only be a contact person""")
public record Party(

	@Schema(description = "The partyId of the party. Sent whenever the source has it", examples = "8e2c9f0b-5a3d-4c11-9d0e-2f1b7a6c4d21") UUID partyId,

	@Schema(description = """
		The personal identity number or organization number, used only when partyId is missing. party-overview maps it \
		to a partyId and discards it. For PRIVATE a personal identity number with 12 digits. For ENTERPRISE an \
		organization number with 10 digits, or for a sole trader the owner's personal identity number with 10 or 12 \
		digits. The check digit must be right. The source removes hyphens, and a leading 16 on an organization number \
		with 12 digits. A number that still breaks these rules is not sent, and the party is sent without ids. \
		party-overview skips a party whose number breaks them""") String legalId,

	@Schema(description = "Whether the party is a person or an enterprise. Required when partyId or legalId is set, except in a CONTACT_SETTING message. A party whose type the source cannot map is sent without ids") PartyType partyType,

	@ArraySchema(arraySchema = @Schema(description = "The role codes of the party in the source. party-overview classifies the party by them and ignores a party without roles, except in CUSTOMER and CONTACT_SETTING messages"),
		schema = @Schema(examples = "APPLICANT")) List<@NotNull @Size(max = 64) String> roles,

	@Schema(description = "The name to show: first and last name, or the name of the organization", examples = "Företaget AB") @Size(max = 255) String name,

	@Schema(description = "The addresses of the party. Each address is sent once") @Size(max = 10) List<@NotNull @Valid Address> addresses,

	@Schema(description = "The contact channels of the party. Each channel is sent once") List<@NotNull @Valid ContactChannel> contactChannels,

	@Schema(description = "Set when the source knows that the party has protected personal data") Protection protection) {
}
