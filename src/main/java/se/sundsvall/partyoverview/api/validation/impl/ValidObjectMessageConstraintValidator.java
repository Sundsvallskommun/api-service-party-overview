package se.sundsvall.partyoverview.api.validation.impl;

import generated.se.sundsvall.partyoverview.ObjectMessage;
import generated.se.sundsvall.partyoverview.Party;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.List;
import se.sundsvall.partyoverview.api.validation.ValidObjectMessage;

import static generated.se.sundsvall.partyoverview.ObjectType.CONTACT_SETTING;
import static generated.se.sundsvall.partyoverview.ObjectType.CUSTOMER;
import static generated.se.sundsvall.partyoverview.Operation.UPDATE;
import static java.util.Objects.isNull;
import static java.util.Objects.nonNull;

/**
 * Checks the rules of the message contract that depend on another field, and reports each broken rule on the field it
 * concerns. A field that is missing although it is always required is reported by its own @NotNull, so a rule that
 * depends on it is not checked. Null parties are reported by the @NotNull on the list elements and skipped here.
 */
public class ValidObjectMessageConstraintValidator implements ConstraintValidator<ValidObjectMessage, ObjectMessage> {

	private static final String SOURCE_MODIFIED_MISSING = "must not be null when operation is UPDATE";
	private static final String PARTIES_MISSING = "must not be null when operation is UPDATE or objectType is CUSTOMER";
	private static final String OBJECT_ID_MISSING = "must not be null when objectType is not CUSTOMER";
	private static final String NOT_ONE_CUSTOMER = "must contain exactly one party when objectType is CUSTOMER";
	private static final String NOT_ONE_CONTACT_SETTING = "must contain exactly one party when objectType is CONTACT_SETTING and operation is UPDATE";
	private static final String PARTY_ID_MISSING = "must not be null when objectType is CONTACT_SETTING and operation is UPDATE";
	private static final String PARTY_TYPE_MISSING = "must not be null when partyId or legalId is set";

	private static final String PARTIES = "parties";

	@Override
	public boolean isValid(final ObjectMessage message, final ConstraintValidatorContext context) {
		if (isNull(message)) {
			return true;
		}

		final var isUpdate = UPDATE == message.getOperation();
		final var objectType = message.getObjectType();
		final var parties = message.getParties();
		var valid = true;

		if (isUpdate && isNull(message.getSourceModified())) {
			valid = addViolation(context, "sourceModified", SOURCE_MODIFIED_MISSING);
		}
		if (nonNull(objectType) && objectType != CUSTOMER && isNull(message.getObjectId())) {
			valid = addViolation(context, "objectId", OBJECT_ID_MISSING);
		}

		if (isNull(parties)) {
			if (isUpdate || objectType == CUSTOMER) {
				valid = addViolation(context, PARTIES, PARTIES_MISSING);
			}
			return valid;
		}

		if (objectType == CUSTOMER && parties.size() != 1) {
			valid = addViolation(context, PARTIES, NOT_ONE_CUSTOMER);
		}
		if (objectType == CONTACT_SETTING && isUpdate) {
			valid = contactSettingPartyIsValid(parties, context) && valid;
		}
		if (nonNull(objectType) && objectType != CONTACT_SETTING) {
			valid = partyTypesAreSet(parties, context) && valid;
		}

		return valid;
	}

	private static boolean contactSettingPartyIsValid(final List<Party> parties, final ConstraintValidatorContext context) {
		if (parties.size() != 1) {
			return addViolation(context, PARTIES, NOT_ONE_CONTACT_SETTING);
		}

		final var party = parties.getFirst();
		if (nonNull(party) && isNull(party.getPartyId())) {
			return addPartyViolation(context, 0, "partyId", PARTY_ID_MISSING);
		}
		return true;
	}

	private static boolean partyTypesAreSet(final List<Party> parties, final ConstraintValidatorContext context) {
		var valid = true;
		for (var index = 0; index < parties.size(); index++) {
			final var party = parties.get(index);
			if (nonNull(party) && hasId(party) && isNull(party.getPartyType())) {
				valid = addPartyViolation(context, index, "partyType", PARTY_TYPE_MISSING);
			}
		}
		return valid;
	}

	private static boolean hasId(final Party party) {
		return nonNull(party.getPartyId()) || nonNull(party.getLegalId());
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
