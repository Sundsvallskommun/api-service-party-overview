package se.sundsvall.partyoverview.api.message.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * What party-overview shows about the object.
 *
 * @param reference     the id the object is shown by
 * @param title         the title of the object
 * @param category      the type or classification of the object in the source
 * @param status        the status code of the object in the source
 * @param validFrom     the first day the object is valid
 * @param validTo       the last day the object is valid
 * @param sourceCreated when the object was created in the source
 */
@Schema(description = "What party-overview shows about the object")
public record ObjectDetails(

	@Schema(description = "The id the object is shown by, e.g. an errand number, assetId or contractId", examples = "KC-26110001") @Size(max = 255) String reference,

	@Schema(description = "The title of the object. The source shortens a longer title", examples = "Fråga om bygglov") @Size(max = 512) String title,

	@Schema(description = "The type or classification of the object in the source", examples = "BUILDING_PERMIT") @Size(max = 255) String category,

	@Schema(description = "The status code of the object in the source. The frontend translates it", examples = "ONGOING") @Size(max = 255) String status,

	@Schema(description = "The first day the object is valid", examples = "2026-01-01") LocalDate validFrom,

	@Schema(description = "The last day the object is valid", examples = "2027-12-31") LocalDate validTo,

	@Schema(description = "When the object was created in the source", examples = "2026-11-18T08:00:00.000+01:00") OffsetDateTime sourceCreated) {
}
