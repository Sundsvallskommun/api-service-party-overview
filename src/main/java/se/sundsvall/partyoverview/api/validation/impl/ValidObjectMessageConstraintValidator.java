package se.sundsvall.partyoverview.api.validation.impl;

import generated.se.sundsvall.partyoverview.ObjectMessage;
import generated.se.sundsvall.partyoverview.Party;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.List;
import se.sundsvall.partyoverview.api.validation.ValidObjectMessage;

import static generated.se.sundsvall.partyoverview.Operation.DELETE;
import static generated.se.sundsvall.partyoverview.Operation.UPDATE;
import static java.util.Objects.isNull;
import static java.util.Objects.nonNull;

/**
 * Checks the rules of the message contract that depend on another field, and reports each broken rule on the field it
 * concerns. The rules that hold for every object type come first, and then the rules of the object type. The switch
 * over the object types has no default, so a new object type in the contract does not compile until it has its rules.
 * <p>
 * A field that is missing although it is always required is reported by its own @NotNull, so a rule that depends on it
 * is not checked. Null parties are reported by the @NotNull on the list elements and skipped here.
 */
public class ValidObjectMessageConstraintValidator implements ConstraintValidator<ValidObjectMessage, ObjectMessage> {

	private static final String SOURCE_MODIFIED_MISSING = "must not be null when operation is UPDATE";
	private static final String PARTIES_MISSING = "must not be null when operation is UPDATE or objectType is CUSTOMER";
	private static final String OBJECT_ID_MISSING = "must not be null when objectType is not CUSTOMER";
	private static final String NOT_ONE_CUSTOMER = "must contain exactly one party when objectType is CUSTOMER";
	private static final String CUSTOMER_ID_MISSING = "must not be null when objectType is CUSTOMER, operation is DELETE and legalId is missing or blank";
	private static final String NOT_ONE_CONTACT_SETTING = "must contain exactly one party when objectType is CONTACT_SETTING and operation is UPDATE";
	private static final String PARTY_ID_MISSING = "must not be null when objectType is CONTACT_SETTING and operation is UPDATE";
	private static final String PARTY_TYPE_MISSING = "must not be null when partyId or legalId is set";
	private static final String BLANK = "must not be blank";

	private static final String OBJECT_ID = "objectId";
	private static final String PARTIES = "parties";

	@Override
	public boolean isValid(final ObjectMessage message, final ConstraintValidatorContext context) {
		if (isNull(message)) {
			return true;
		}

		// Every check runs, so that all broken rules are reported
		var valid = sourceModifiedRuleHolds(message, context);
		valid = objectIdIsNotBlank(message, context) && valid;
		valid = partiesRuleHolds(message, context) && valid;
		return objectTypeRulesHold(message, context) && valid;
	}

	private static boolean sourceModifiedRuleHolds(final ObjectMessage message, final ConstraintValidatorContext context) {
		if (isUpdate(message) && isNull(message.getSourceModified())) {
			return addViolation(context, "sourceModified", SOURCE_MODIFIED_MISSING);
		}
		return true;
	}

	/**
	 * Checks that objectId is not blank when it is present. It may be left out for CUSTOMER.
	 */
	private static boolean objectIdIsNotBlank(final ObjectMessage message, final ConstraintValidatorContext context) {
		final var objectId = message.getObjectId();
		if (nonNull(objectId) && objectId.isBlank()) {
			return addViolation(context, OBJECT_ID, BLANK);
		}
		return true;
	}

	private static boolean partiesRuleHolds(final ObjectMessage message, final ConstraintValidatorContext context) {
		if (isUpdate(message) && isNull(message.getParties())) {
			return addViolation(context, PARTIES, PARTIES_MISSING);
		}
		return true;
	}

	private static boolean objectTypeRulesHold(final ObjectMessage message, final ConstraintValidatorContext context) {
		final var objectType = message.getObjectType();
		if (isNull(objectType)) {
			return true;
		}

		return switch (objectType) {
			case ERRAND, ASSET, CONTRACT -> objectRulesHold(message, context);
			case CUSTOMER -> customerRulesHold(message, context);
			case CONTACT_SETTING -> contactSettingRulesHold(message, context);
		};
	}

	/**
	 * ERRAND, ASSET and CONTRACT: objectId is required, and a party with an id has a partyType.
	 */
	private static boolean objectRulesHold(final ObjectMessage message, final ConstraintValidatorContext context) {
		final var valid = objectIdIsSet(message, context);
		return partyTypesAreSet(message.getParties(), context) && valid;
	}

	/**
	 * CUSTOMER: objectId may be left out, and there is exactly one party, the customer, also for DELETE. The party has a
	 * partyType when it has an id. In a DELETE the party has an id, since a DELETE without one cannot remove the customer
	 * and would otherwise pass unnoticed. An UPDATE without one is ignored by the mapping.
	 */
	private static boolean customerRulesHold(final ObjectMessage message, final ConstraintValidatorContext context) {
		final var parties = message.getParties();
		if (isNull(parties)) {
			// partiesRuleHolds reports a missing list for UPDATE
			return isUpdate(message) || addViolation(context, PARTIES, PARTIES_MISSING);
		}

		var valid = partyTypesAreSet(parties, context);
		if (parties.size() != 1) {
			valid = addViolation(context, PARTIES, NOT_ONE_CUSTOMER);
		} else if (DELETE == message.getOperation() && nonNull(parties.getFirst()) && !hasId(parties.getFirst())) {
			valid = addPartyViolation(context, 0, "partyId", CUSTOMER_ID_MISSING);
		}
		return valid;
	}

	/**
	 * CONTACT_SETTING: objectId is required. An UPDATE has exactly one party, with partyId, and a DELETE needs no parties.
	 * The party needs no partyType, since ContactSettings does not know it.
	 */
	private static boolean contactSettingRulesHold(final ObjectMessage message, final ConstraintValidatorContext context) {
		final var valid = objectIdIsSet(message, context);
		final var parties = message.getParties();
		if (!isUpdate(message) || isNull(parties)) {
			return valid;
		}

		if (parties.size() != 1) {
			return addViolation(context, PARTIES, NOT_ONE_CONTACT_SETTING);
		}
		final var party = parties.getFirst();
		if (nonNull(party) && isNull(party.getPartyId())) {
			return addPartyViolation(context, 0, "partyId", PARTY_ID_MISSING);
		}
		return valid;
	}

	private static boolean objectIdIsSet(final ObjectMessage message, final ConstraintValidatorContext context) {
		if (isNull(message.getObjectId())) {
			return addViolation(context, OBJECT_ID, OBJECT_ID_MISSING);
		}
		return true;
	}

	private static boolean partyTypesAreSet(final List<Party> parties, final ConstraintValidatorContext context) {
		if (isNull(parties)) {
			return true;
		}

		var valid = true;
		for (var index = 0; index < parties.size(); index++) {
			final var party = parties.get(index);
			if (nonNull(party) && hasId(party) && isNull(party.getPartyType())) {
				valid = addPartyViolation(context, index, "partyType", PARTY_TYPE_MISSING);
			}
		}
		return valid;
	}

	private static boolean isUpdate(final ObjectMessage message) {
		return UPDATE == message.getOperation();
	}

	/**
	 * A blank legalId counts as no legalId, so a party whose legalId is empty is a party without ids.
	 */
	private static boolean hasId(final Party party) {
		return nonNull(party.getPartyId()) || (nonNull(party.getLegalId()) && !party.getLegalId().isBlank());
	}

	private static boolean addViolation(final ConstraintValidatorContext context, final String field, final String message) {
		context.disableDefaultConstraintViolation();
		context.buildConstraintViolationWithTemplate(message)
			.addPropertyNode(field)
			.addConstraintViolation();
		return false;
	}

	private static boolean addPartyViolation(final ConstraintValidatorContext context, final int index, final String field, final String message) {
		context.disableDefaultConstraintViolation();
		context.buildConstraintViolationWithTemplate(message)
			.addPropertyNode(PARTIES)
			.addPropertyNode(field)
			.inIterable()
			.atIndex(index)
			.addConstraintViolation();
		return false;
	}
}
