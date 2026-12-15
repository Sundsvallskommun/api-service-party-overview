package se.sundsvall.partyoverview.api.validation.impl;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Arrays;
import se.sundsvall.partyoverview.api.model.CustomerLookup;
import se.sundsvall.partyoverview.api.validation.ValidLegalId;
import se.sundsvall.partyoverview.integration.db.model.PartyType;
import se.sundsvall.partyoverview.integration.util.LegalIdUtil;

import static org.apache.commons.lang3.StringUtils.isBlank;

/**
 * Checks the legalId by the format of the party type, with {@link LegalIdUtil}. A lookup whose legalId is blank, or
 * whose party type is missing or unknown, is left to the constraints of those fields.
 */
public class ValidLegalIdConstraintValidator implements ConstraintValidator<ValidLegalId, CustomerLookup> {

	@Override
	public boolean isValid(final CustomerLookup lookup, final ConstraintValidatorContext context) {
		if (isBlank(lookup.getLegalId()) || !isPartyType(lookup.getPartyType())) {
			return true;
		}
		if (LegalIdUtil.isValid(PartyType.valueOf(lookup.getPartyType()), lookup.getLegalId())) {
			return true;
		}
		context.disableDefaultConstraintViolation();
		context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
			.addPropertyNode("legalId")
			.addConstraintViolation();
		return false;
	}

	private static boolean isPartyType(final String partyType) {
		return Arrays.stream(PartyType.values()).anyMatch(type -> type.name().equals(partyType));
	}
}
