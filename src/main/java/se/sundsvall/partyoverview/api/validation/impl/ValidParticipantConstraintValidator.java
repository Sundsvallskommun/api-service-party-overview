package se.sundsvall.partyoverview.api.validation.impl;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import se.sundsvall.dept44.common.validators.annotation.impl.ValidUuidConstraintValidator;
import se.sundsvall.partyoverview.api.model.Participant;
import se.sundsvall.partyoverview.api.validation.ValidParticipant;

public class ValidParticipantConstraintValidator implements ConstraintValidator<ValidParticipant, Participant> {

	private static final int MAX_LENGTH = 255;
	private static final String PARTY_ID = "partyId";
	private static final ValidUuidConstraintValidator UUID_VALIDATOR = new ValidUuidConstraintValidator();

	@Override
	public boolean isValid(final Participant participant, final ConstraintValidatorContext context) {
		if (participant.getValue() == null) {
			return true;
		}
		final var value = participant.getValue().strip();
		final var length = value.codePointCount(0, value.length());
		if (length >= 1 && length <= MAX_LENGTH && (!PARTY_ID.equals(participant.getType()) || UUID_VALIDATOR.isValid(value))) {
			return true;
		}
		context.disableDefaultConstraintViolation();
		context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
			.addPropertyNode("value")
			.addConstraintViolation();
		return false;
	}
}
