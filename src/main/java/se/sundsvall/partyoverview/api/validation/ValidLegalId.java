package se.sundsvall.partyoverview.api.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import se.sundsvall.partyoverview.api.validation.impl.ValidLegalIdConstraintValidator;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

/**
 * The legalId of a lookup has the format of its party type and a right check digit. The violation is reported on
 * legalId, and its message never holds the number.
 */
@Documented
@Target(TYPE)
@Retention(RUNTIME)
@Constraint(validatedBy = ValidLegalIdConstraintValidator.class)
public @interface ValidLegalId {

	String message() default "must be a personal identity number with 12 digits for PRIVATE, or for ENTERPRISE an organization number with 10 digits "
		+ "or a sole trader's personal identity number with 10 or 12 digits, written without a hyphen and with a right check digit";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};
}
