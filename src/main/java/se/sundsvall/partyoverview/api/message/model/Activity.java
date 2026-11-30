package se.sundsvall.partyoverview.api.message.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

/**
 * Something that happened to the object in the change the message carries.
 *
 * @param type        what happened, in the source's own terms
 * @param description a short text about what happened
 * @param performedBy who did it
 * @param occurredAt  when it happened
 */
@Schema(description = "Something that happened to the object in this change")
public record Activity(

	@Schema(description = "What happened. The source decides the values", examples = "STATUS_CHANGED") @NotBlank @Size(min = 1, max = 64) String type,

	@Schema(description = "A short text about what happened, without personal data", examples = "Status changed to ONGOING") @Size(max = 1024) String description,

	@Schema(description = "Who did it") @Valid PerformedBy performedBy,

	@Schema(description = "When it happened", examples = "2026-11-20T10:15:30.123+01:00") @NotNull OffsetDateTime occurredAt) {
}
