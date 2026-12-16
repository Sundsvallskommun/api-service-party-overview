package se.sundsvall.partyoverview.api.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import se.sundsvall.partyoverview.api.validation.impl.ValidParticipantConstraintValidator;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

/**
 * A participant's value must have 1-255 characters when it is trimmed, and be a UUID for the type {@code partyId}. The
 * violation is put on {@code value}. A missing type or value is left to {@code @NotNull}.
 */
@Documented
@Target(TYPE)
@Retention(RUNTIME)
@Constraint(validatedBy = ValidParticipantConstraintValidator.class)
public @interface ValidParticipant {

	String message() default "must have 1-255 characters when it is trimmed, and be a UUID for the type partyId";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};
}
