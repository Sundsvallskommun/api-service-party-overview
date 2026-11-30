package se.sundsvall.partyoverview.api.message.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * An address of a party.
 *
 * @param type       the type of the address
 * @param careOf     the care of line
 * @param street     the street address
 * @param postalCode the postal code
 * @param city       the city
 * @param country    the country
 */
@Schema(description = "An address of a party. An address without a type in the source is sent as POSTAL_ADDRESS, and an address where every field is empty is not sent")
public record Address(

	@Schema(description = "The type of the address") @NotNull AddressType type,

	@Schema(description = "The care of line", examples = "Anna Andersson") @Size(max = 255) String careOf,

	@Schema(description = "The street address", examples = "Storgatan 1") @Size(max = 255) String street,

	@Schema(description = "The postal code", examples = "85230") @Size(max = 16) String postalCode,

	@Schema(description = "The city", examples = "Sundsvall") @Size(max = 255) String city,

	@Schema(description = "The country", examples = "Sverige") @Size(max = 255) String country) {
}
