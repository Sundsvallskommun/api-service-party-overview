package se.sundsvall.partyoverview.api.validation;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.hibernate.validator.HibernateValidator;

/**
 * A validator with the message constraints, built the way the service's validator gets them, without a Spring context.
 */
public final class MessageTestValidator {

	private MessageTestValidator() {}

	public static Validator create() {
		final var configuration = Validation.byProvider(HibernateValidator.class).configure();
		MessageValidationConfiguration.addConstraints(configuration);
		return configuration.buildValidatorFactory().getValidator();
	}
}
