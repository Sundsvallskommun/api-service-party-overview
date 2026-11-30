package se.sundsvall.partyoverview.api.message;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import se.sundsvall.dept44.util.ResourceUtils;
import se.sundsvall.partyoverview.api.message.model.ObjectMessage;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES;

/**
 * Proves that what a source writes with the models it generates from the message contract is what party-overview
 * reads. The models in generated.se.sundsvall.partyoverview are generated from the checked-in AsyncAPI document with
 * the options the README gives the sources, and AsyncApiSpecificationIT keeps that document equal to the one the
 * service serves.
 * <p>
 * The message sets every property, and the mapper here fails on an unknown property, so a property that one of the
 * models lacks or names differently fails the test. The service's own mapper ignores unknown properties and would hide
 * it.
 * <p>
 * After a change of the message classes this test reads the old baseline until target/asyncapi.yaml from
 * AsyncApiSpecificationIT has been copied over it.
 */
class ProducerModelTest {

	private static final JsonMapper JSON_MAPPER = JsonMapper.builder().enable(FAIL_ON_UNKNOWN_PROPERTIES).build();
	private static final YAMLMapper YAML_MAPPER = new YAMLMapper();

	@Test
	void serviceReadsWhatProducerWrites() {
		final var message = readMessage();

		final var written = JSON_MAPPER.writeValueAsString(JSON_MAPPER.treeToValue(message, generated.se.sundsvall.partyoverview.ObjectMessage.class));
		final var read = JSON_MAPPER.readValue(written, ObjectMessage.class);

		assertThatJson(written).isEqualTo(message);
		assertThatJson(JSON_MAPPER.writeValueAsString(read)).isEqualTo(message);
	}

	@Test
	void producerLeavesOutPartiesItHasNotSet() {
		final var message = new generated.se.sundsvall.partyoverview.ObjectMessage()
			.withOperation(generated.se.sundsvall.partyoverview.Operation.UPDATE)
			.withObjectType(generated.se.sundsvall.partyoverview.ObjectType.ERRAND)
			.withMunicipalityId("2281")
			.withVersion(12L);

		// An empty list would remove every engagement of the object, while a missing one is dead-lettered
		assertThat(JSON_MAPPER.valueToTree(message).has("parties")).isFalse();
	}

	@Test
	void messageSetsEveryProperty() {
		final var schemas = YAML_MAPPER.readTree(ResourceUtils.asString(new ClassPathResource("api/asyncapi.yaml"))).at("/components/schemas");
		final var message = readMessage();

		// A new object schema fails here until the message sets its properties and the test checks them
		assertThat(schemas.properties().stream().filter(schema -> "object".equals(schema.getValue().path("type").asString())).map(Map.Entry::getKey))
			.containsExactlyInAnyOrder("ObjectMessage", "ObjectDetails", "Activity", "PerformedBy", "Party", "Address", "ContactChannel");
		assertThat(keys(message)).containsExactlyInAnyOrderElementsOf(keys(schemas.at("/ObjectMessage/properties")));
		assertThat(keys(message.at("/object"))).containsExactlyInAnyOrderElementsOf(keys(schemas.at("/ObjectDetails/properties")));
		assertThat(keys(message.at("/activities/0"))).containsExactlyInAnyOrderElementsOf(keys(schemas.at("/Activity/properties")));
		assertThat(keys(message.at("/activities/0/performedBy"))).containsExactlyInAnyOrderElementsOf(keys(schemas.at("/PerformedBy/properties")));
		assertThat(keys(message.at("/parties/0"))).containsExactlyInAnyOrderElementsOf(keys(schemas.at("/Party/properties")));
		assertThat(keys(message.at("/parties/0/addresses/0"))).containsExactlyInAnyOrderElementsOf(keys(schemas.at("/Address/properties")));
		assertThat(keys(message.at("/parties/0/contactChannels/0"))).containsExactlyInAnyOrderElementsOf(keys(schemas.at("/ContactChannel/properties")));
	}

	private static JsonNode readMessage() {
		return JSON_MAPPER.readTree(ResourceUtils.asString(new ClassPathResource("message/full-message.json")));
	}

	private static List<String> keys(final JsonNode node) {
		return node.properties().stream().map(Map.Entry::getKey).toList();
	}
}
