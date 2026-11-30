package se.sundsvall.partyoverview.api.message.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import se.sundsvall.dept44.common.validators.annotation.ValidMunicipalityId;
import se.sundsvall.dept44.common.validators.annotation.ValidNamespace;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/**
 * A change of an object in a source, as the source publishes it to party-overview. party-overview owns this contract,
 * and its JSON is what every source publishes, so a field is not renamed or removed without the sources.
 * <p>
 * The annotations check each field on its own. The rules that depend on other fields, such as sourceModified being
 * required for UPDATE only, are in the descriptions and not in the schema.
 *
 * @param operation      what the message does with the object
 * @param objectType     the type of the object
 * @param municipalityId the municipality the object belongs to
 * @param namespace      the namespace of the object in the source
 * @param objectId       the id of the object in the source
 * @param version        the version of the object, which grows with every published change
 * @param sourceModified when the object was last changed in the source
 * @param activities     what happened in this change
 * @param object         the object itself
 * @param parties        the parties of the object
 */
@Schema(description = """
	A change of an object in a source. sourceModified and parties are required for UPDATE, and objectId for every object \
	type except CUSTOMER. A CUSTOMER message has exactly one party, the customer, also for DELETE. A CONTACT_SETTING \
	UPDATE has exactly one party, with partyId, the one the setting belongs to, and a CONTACT_SETTING DELETE needs no \
	parties""")
public record ObjectMessage(

	@Schema(description = "What the message does with the object") @NotNull Operation operation,

	@Schema(description = "The type of the object") @NotNull ObjectType objectType,

	@Schema(description = "The municipality the object belongs to: the code of an existing Swedish municipality, with four digits",
		examples = "2281",
		pattern = "^\\d{4}$",
		requiredMode = REQUIRED) @ValidMunicipalityId String municipalityId,

	@Schema(description = "The namespace of the object in the source. Without it the object and the contact details are global",
		examples = "CONTACTCENTER",
		pattern = "^[\\w-]{2,32}$") @ValidNamespace(nullable = true) String namespace,

	@Schema(description = "The id of the object in the source, never a personal identity number. Required for every object type except CUSTOMER",
		examples = "f0882f1d-06bc-47fd-b017-1d8307f5ce95") @Size(min = 1, max = 255) String objectId,

	@Schema(description = "The version of the object. It grows with every published change of the object. A DELETE carries at least the latest version. After a DELETE, an UPDATE of the object is applied only with a higher version",
		examples = "12") @NotNull Long version,

	@Schema(description = "When the object was last changed in the source. Required for UPDATE. The newest one wins when sources disagree about a party's name and addresses",
		examples = "2026-11-20T10:15:30.123+01:00") OffsetDateTime sourceModified,

	@Schema(description = "What happened in this change. Empty at the initial load") List<@NotNull @Valid Activity> activities,

	@Schema(description = "The object itself") @Valid ObjectDetails object,

	@Schema(
		description = "The parties of the object. Required for UPDATE, where it may be empty. A CUSTOMER message has exactly one party, the customer, also for DELETE. A CONTACT_SETTING UPDATE has exactly one party, with partyId") List<@NotNull @Valid Party> parties) {

	/**
	 * The version of this contract, the info.version of the AsyncAPI document. It is not the service's version. The
	 * Message contract section of the README says when to bump it.
	 */
	public static final String CONTRACT_VERSION = "1.0";
}
