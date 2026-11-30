package se.sundsvall.partyoverview.api.message.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * A contact channel of a party.
 *
 * @param type  the type of the channel
 * @param value the email address or phone number
 */
@Schema(description = "A contact channel of a party")
public record ContactChannel(

	@Schema(description = "The type of the channel") @NotNull ContactChannelType type,

	@Schema(description = "The email address or phone number. party-overview trims it and skips a channel whose value is empty", examples = "info@foretaget.se") @NotNull @Size(max = 255) String value) {
}
