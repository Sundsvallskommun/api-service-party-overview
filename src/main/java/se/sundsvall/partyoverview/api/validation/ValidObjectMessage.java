package se.sundsvall.partyoverview.api.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import se.sundsvall.partyoverview.api.validation.impl.ValidObjectMessageConstraintValidator;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

/**
 * The rules of the message contract that depend on another field of the message. The YAML document only describes
 * them, so the generated ObjectMessage cannot carry them. It also checks that objectId is not blank when it is set,
 * since objectId may be left out for CUSTOMER. MessageValidationConfiguration adds this constraint to it.
 */
@Documented
@Target(TYPE)
@Retention(RUNTIME)
@Constraint(validatedBy = ValidObjectMessageConstraintValidator.class)
public @interface ValidObjectMessage {

	String message() default "breaks a rule that depends on another field";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};
}
