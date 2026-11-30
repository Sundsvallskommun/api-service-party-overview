package se.sundsvall.partyoverview.api.message.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/**
 * Who performed an activity.
 *
 * @param type  the kind of identity in value
 * @param value the identity, as the source has it
 */
@Schema(description = "Who performed an activity")
public record PerformedBy(

	@Schema(description = "The kind of identity in value, e.g. AD_ACCOUNT, PARTY_ID or SYSTEM", examples = "AD_ACCOUNT") @Size(max = 32) String type,

	@Schema(description = "The identity, from X-Sent-By in the source", examples = "joe01doe") @Size(max = 255) String value) {
}
