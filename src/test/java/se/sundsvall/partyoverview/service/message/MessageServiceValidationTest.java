package se.sundsvall.partyoverview.service.message;

import generated.se.sundsvall.partyoverview.Address;
import generated.se.sundsvall.partyoverview.ObjectMessage;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static generated.se.sundsvall.partyoverview.AddressType.POSTAL_ADDRESS;
import static generated.se.sundsvall.partyoverview.ContactChannelType.EMAIL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.verifyNoInteractions;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OBJECT_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P1;
import static se.sundsvall.partyoverview.service.message.MessageTestData.PERSONAL_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOURCE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.address;
import static se.sundsvall.partyoverview.service.message.MessageTestData.channel;
import static se.sundsvall.partyoverview.service.message.MessageTestData.partyWithoutId;
import static se.sundsvall.partyoverview.service.message.MessageTestData.privateParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.update;

/**
 * An invalid message is rejected by {@link MessageService} with {@link ConstraintViolationException} before anything is
 * looked up or written: one case per mandatory field in §3.1, and the rules that depend on another field.
 */
class MessageServiceValidationTest extends AbstractMessageFlowTest {

	static Stream<Arguments> invalidMessages() {
		return Stream.of(
			invalid("operation", message -> message.setOperation(null)),
			invalid("objectType", message -> message.setObjectType(null)),
			invalid("municipalityId", message -> message.setMunicipalityId(null)),
			invalid("version", message -> message.setVersion(null)),
			invalid("objectId", message -> message.setObjectId(null)),
			invalid("objectId", message -> message.setObjectId(" ")),
			invalid("sourceModified", message -> message.setSourceModified(null)),
			invalid("parties", message -> message.setParties(null)),
			invalid("activities[0].type", message -> message.getActivities().getFirst().setType(null)),
			invalid("activities[0].type", message -> message.getActivities().getFirst().setType(" ")),
			invalid("activities[0].occurredAt", message -> message.getActivities().getFirst().setOccurredAt(null)),
			invalid("parties[0].partyType", message -> message.getParties().getFirst().setPartyType(null)),
			invalid("parties[1].partyType", message -> message.getParties().add(partyWithoutId("APPLICANT").withLegalId(PERSONAL_NUMBER))),
			invalid("parties[0].addresses[0].type", message -> message.getParties().getFirst().setAddresses(new ArrayList<>(List.of(new Address().withStreet("Gatan 1"))))),
			invalid("parties[0].addresses", message -> message.getParties().getFirst().setAddresses(new ArrayList<>(IntStream.rangeClosed(1, 11)
				.mapToObj(index -> address(POSTAL_ADDRESS, "Gatan " + index))
				.toList()))),
			invalid("parties[0].contactChannels[0].type", message -> message.getParties().getFirst()
				.setContactChannels(new ArrayList<>(List.of(channel(null, "a@x.se"))))),
			invalid("parties[0].contactChannels[0].value", message -> message.getParties().getFirst()
				.setContactChannels(new ArrayList<>(List.of(channel(EMAIL, null))))),
			invalid("object.title", message -> message.getObject().setTitle("x".repeat(513))),
			invalid("parties[0].name", message -> message.getParties().getFirst().setName("x".repeat(256))));
	}

	private static Arguments invalid(final String path, final Consumer<ObjectMessage> change) {
		return arguments(path, change);
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("invalidMessages")
	void anInvalidMessageIsRejectedBeforeAnythingIsDone(final String path, final Consumer<ObjectMessage> change) {
		final var message = update(1, privateParty(P1, "APPLICANT"));
		change.accept(message);

		final var thrown = catchThrowableOfType(ConstraintViolationException.class, () -> handle(message));

		assertThat(thrown).isNotNull();
		assertThat(thrown.getConstraintViolations()).extracting(ConstraintViolation::getPropertyPath).map(Object::toString)
			.anySatisfy(propertyPath -> assertThat(propertyPath).endsWith(path));
		assertThat(sourceObject(SOURCE, OBJECT_ID)).isNull();
		assertThat(customer(P1)).isNull();
		verifyNoInteractions(citizenIntegration, legalEntityIntegration);
	}

	@Test
	void aPartyWithoutIdNeedsNoPartyType() {
		handle(update(1, privateParty(P1, "APPLICANT"), partyWithoutId("CONTACT").withName("Anna")));

		assertThat(contacts(P1)).singleElement().satisfies(row -> assertThat(row.get("name")).isEqualTo("Anna"));
	}
}
