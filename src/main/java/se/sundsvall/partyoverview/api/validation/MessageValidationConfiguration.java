package se.sundsvall.partyoverview.api.validation;

import generated.se.sundsvall.partyoverview.Activity;
import generated.se.sundsvall.partyoverview.ObjectMessage;
import generated.se.sundsvall.partyoverview.Party;
import org.hibernate.validator.HibernateValidatorConfiguration;
import org.hibernate.validator.cfg.GenericConstraintDef;
import org.hibernate.validator.cfg.defs.NotBlankDef;
import org.hibernate.validator.cfg.defs.NotNullDef;
import org.hibernate.validator.cfg.defs.SizeDef;
import org.springframework.boot.validation.autoconfigure.ValidationConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import se.sundsvall.dept44.common.validators.annotation.ValidMunicipalityId;

/**
 * Adds the rules of the message contract that the generated message classes lack to the validator that Spring Boot
 * configures. Method validation of a {@code @Validated} bean then checks the whole message body, provided the
 * {@code ObjectMessage} parameter is annotated {@code @Valid}. Without it, method validation checks none of these
 * rules, {@link ValidObjectMessage} included. A {@code @Valid} on the payload of a {@code @RabbitListener} does not
 * validate, since Spring AMQP only validates payloads when a validator is registered with its listener registrar.
 * <p>
 * The classes are generated from src/main/resources/api/party-overview-messages.yaml with jsonschema2pojo, which turns
 * the schema into annotations on the fields. The schema has no keyword for an existing municipality code,
 * jsonschema2pojo turns minLength into @Size, which accepts whitespace, and it ignores the rules on the items of an
 * array. These rules are therefore added to the same fields here, with Hibernate Validator's programmatic mapping.
 * The rules that depend on another field are {@link ValidObjectMessage}, which is added to ObjectMessage the same way.
 * <p>
 * The validator is cast to Hibernate Validator, the only provider the service has. Another provider fails at startup
 * instead of leaving the rules out.
 */
@Configuration(proxyBeanMethods = false)
public class MessageValidationConfiguration {

	private static final int ROLE_MAX_LENGTH = 64;

	@Bean
	ValidationConfigurationCustomizer messageConstraints() {
		return configuration -> addConstraints((HibernateValidatorConfiguration) configuration);
	}

	static void addConstraints(final HibernateValidatorConfiguration configuration) {
		final var mapping = configuration.createConstraintMapping();

		// The generated @NotNull reports a missing municipalityId
		mapping.type(ObjectMessage.class)
			.constraint(new GenericConstraintDef<>(ValidObjectMessage.class))
			.field("municipalityId").constraint(new GenericConstraintDef<>(ValidMunicipalityId.class).param("nullable", true))
			.field("activities").containerElementType().constraint(new NotNullDef())
			.field("parties").containerElementType().constraint(new NotNullDef());

		mapping.type(Activity.class)
			.field("type").constraint(new NotBlankDef());

		mapping.type(Party.class)
			.field("roles").containerElementType().constraint(new NotNullDef()).constraint(new SizeDef().max(ROLE_MAX_LENGTH))
			.field("addresses").containerElementType().constraint(new NotNullDef())
			.field("contactChannels").containerElementType().constraint(new NotNullDef());

		configuration.addMapping(mapping);
	}
}
