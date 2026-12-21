package se.sundsvall.partyoverview.integration.rabbitmq;

import generated.se.sundsvall.partyoverview.ObjectMessage;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.deser.std.StdScalarDeserializer;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.exc.ValueInstantiationException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.type.LogicalType;

import static java.time.format.DateTimeFormatter.ISO_LOCAL_DATE;
import static java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME;
import static se.sundsvall.partyoverview.integration.util.UuidUtil.isUuid;

/**
 * Reads the body of a message from the sources' queue, strictly as the contract says (§3.1, §3.7).
 * <p>
 * The mapper is the service's own, rebuilt so that it has the service's modules and settings, but without any type
 * coercion: a value of the wrong type fails instead of being converted. The coercions are turned off per type, so that
 * they hold whatever the service's mapper allows: a string or a decimal into an integer, and a number or a boolean into
 * a string. Jackson also reads a number or a string of digits as a timestamp, a date from an array and a UUID in
 * base64, whatever its settings, and by default a date from a string with a time or from a number of days. So
 * {@link OffsetDateTime} is read only from a string in ISO 8601 with an offset, {@link LocalDate} only from a string
 * {@code yyyy-MM-dd}, and a {@link UUID} only in its form with 36 characters and hyphens. An unknown field is ignored.
 * The service's mapper is left as it is.
 * <p>
 * A body that cannot be read is rejected with an exception that names the field and what it must be, but not its
 * value. Jackson's own messages quote the value, which may be a personal identity number, and a stack trace is not
 * masked in the log.
 */
@Component
public class MessageBodyReader {

	private static final String VALUES = "one of the contract's values";
	private static final Map<Class<?>, String> EXPECTED = Map.of(
		String.class, "a string",
		Long.class, "an integer",
		Integer.class, "an integer",
		OffsetDateTime.class, "a timestamp in ISO 8601 with an offset",
		LocalDate.class, "a date in ISO 8601 without a time",
		UUID.class, "a UUID with 36 characters and hyphens");

	private final JsonMapper jsonMapper;

	public MessageBodyReader(final JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper.rebuild()
			.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
			.withCoercionConfig(LogicalType.Integer, config -> config
				.setCoercion(CoercionInputShape.String, CoercionAction.Fail)
				.setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail)
				.setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
				.setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
			.withCoercionConfig(LogicalType.Textual, config -> config
				.setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
				.setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
				.setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
			.addModule(new SimpleModule("strict-message")
				.addDeserializer(OffsetDateTime.class, new StrictDeserializer<>(OffsetDateTime.class, parsing(text -> OffsetDateTime.parse(text, ISO_OFFSET_DATE_TIME))))
				.addDeserializer(LocalDate.class, new StrictDeserializer<>(LocalDate.class, parsing(text -> LocalDate.parse(text, ISO_LOCAL_DATE))))
				.addDeserializer(UUID.class, new StrictDeserializer<>(UUID.class, text -> {
					if (isUuid(text)) {
						return UUID.fromString(text);
					}
					return null;
				})))
			.build();
	}

	/**
	 * @param  body                              the message's body
	 * @return                                   the message
	 * @throws AmqpRejectAndDontRequeueException if the body is not a JSON object that follows the contract's types, or is
	 *                                           {@code null}
	 */
	public ObjectMessage read(final byte[] body) {
		final ObjectMessage message;
		try {
			message = jsonMapper.readValue(body, ObjectMessage.class);
		} catch (final JacksonException e) {
			throw new AmqpRejectAndDontRequeueException("The body breaks the message contract" + at(e) + expected(e));
		}
		if (message == null) {
			throw new AmqpRejectAndDontRequeueException("The body is null");
		}
		return message;
	}

	/**
	 * @return where in the body the failure is, as a JSON pointer, or nothing when the body is not JSON
	 */
	private static String at(final JacksonException exception) {
		if (exception.getPath().isEmpty()) {
			return "";
		}
		return exception.getPath().stream()
			.map(MessageBodyReader::step)
			.collect(Collectors.joining("/", " at /", ""));
	}

	private static String step(final JacksonException.Reference reference) {
		if (reference.getPropertyName() != null) {
			return reference.getPropertyName();
		}
		return String.valueOf(reference.getIndex());
	}

	/**
	 * @return what the field must be, from the type Jackson expected, which never holds a value from the body
	 */
	private static String expected(final JacksonException exception) {
		final var type = targetType(exception);
		if (type == null) {
			return "";
		}
		if (type.isEnum()) {
			return ", which must be " + VALUES;
		}
		if (EXPECTED.containsKey(type)) {
			return ", which must be " + EXPECTED.get(type);
		}
		return ", which must be of the type " + type.getSimpleName();
	}

	/**
	 * @return the type Jackson expected, or null when it does not say. A value that a generated enum's
	 *         {@code @JsonCreator} refuses gives a {@link ValueInstantiationException}.
	 */
	private static Class<?> targetType(final JacksonException exception) {
		if (exception instanceof final MismatchedInputException mismatch) {
			return mismatch.getTargetType();
		}
		if (exception instanceof final ValueInstantiationException instantiation) {
			return instantiation.getType().getRawClass();
		}
		return null;
	}

	/**
	 * @return the parser, which gives {@code null} for text that it cannot parse
	 */
	private static <T> Function<String, T> parsing(final Function<String, T> parser) {
		return text -> {
			try {
				return parser.apply(text);
			} catch (final DateTimeParseException _) {
				return null;
			}
		};
	}

	/**
	 * Reads a value only from a JSON string that the parser takes. Anything else fails without the value.
	 */
	private static final class StrictDeserializer<T> extends StdScalarDeserializer<T> {

		private final Function<String, T> parser;

		private StrictDeserializer(final Class<T> type, final Function<String, T> parser) {
			super(type);
			this.parser = parser;
		}

		@Override
		public T deserialize(final JsonParser jsonParser, final DeserializationContext context) {
			if (jsonParser.currentToken() == JsonToken.VALUE_STRING) {
				final var value = parser.apply(jsonParser.getString());
				if (value != null) {
					return value;
				}
			}
			throw MismatchedInputException.from(jsonParser, handledType(), "Not " + EXPECTED.get(handledType()));
		}
	}
}
