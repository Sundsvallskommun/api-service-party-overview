package se.sundsvall.partyoverview.api.message;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import se.sundsvall.dept44.util.ResourceUtils;
import se.sundsvall.partyoverview.api.message.model.ObjectMessage;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

import static java.nio.file.Files.writeString;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.util.StringUtils.uncapitalize;

class MessagesAsyncApiTest {

	private static final YAMLMapper YAML_MAPPER = new YAMLMapper();

	private final String yaml = new MessagesAsyncApi("api-partyoverview").yaml();
	private final JsonNode document = YAML_MAPPER.readTree(yaml);

	/**
	 * Compares the document with the baseline already in the test phase, which also catches a baseline that
	 * ProducerModelTest would read stale. The document is written before the comparison, so a failed run leaves the new
	 * baseline in target/asyncapi.yaml, also when other tests in the phase fail.
	 */
	@Test
	void documentIsTheBaseline() throws IOException {
		writeString(Path.of("target/asyncapi.yaml"), yaml);

		assertThat(yaml).isEqualToNormalizingNewlines(ResourceUtils.asString(new ClassPathResource("api/asyncapi.yaml")));
	}

	@Test
	void everyRoutingKeyHasAChannel() {
		assertThat(document.at("/channels").values().stream().map(channel -> channel.at("/address").asString()))
			.containsExactly(
				"errand.update", "errand.delete",
				"asset.update", "asset.delete",
				"contract.update", "contract.delete",
				"customer.update", "customer.delete",
				"contact_setting.update", "contact_setting.delete");
	}

	@Test
	void channelIdIsTheRoutingKeyInCamelCase() {
		assertThat(document.at("/channels/contactSettingUpdate/address").asString()).isEqualTo("contact_setting.update");
		assertThat(document.at("/operations/receiveContactSettingUpdate/channel/$ref").asString()).isEqualTo("#/channels/contactSettingUpdate");
	}

	@Test
	void everyChannelHasAReceiveOperation() {
		assertThat(document.at("/operations").properties()).hasSize(10).allSatisfy(operation -> {
			final var channel = uncapitalize(operation.getKey().substring("receive".length()));
			assertThat(operation.getValue().at("/action").asString()).isEqualTo("receive");
			assertThat(operation.getValue().at("/channel/$ref").asString()).isEqualTo("#/channels/" + channel);
			assertThat(document.at("/channels").has(channel)).isTrue();
		});
	}

	@Test
	void messageHasCloudEventsHeadersAndPayload() {
		final var message = document.at("/components/messages/ObjectMessage");

		assertThat(message.at("/headers/required").values().stream().map(JsonNode::asString))
			.containsExactly("cloudEvents:specversion", "cloudEvents:id", "cloudEvents:source", "cloudEvents:type");
		assertThat(message.at("/headers/properties").properties().stream().map(Map.Entry::getKey))
			.containsExactly("cloudEvents:specversion", "cloudEvents:id", "cloudEvents:source", "cloudEvents:type", "cloudEvents:time",
				"cloudEvents:subject", "x-request-id");
		assertThat(message.at("/payload/$ref").asString()).isEqualTo("#/components/schemas/ObjectMessage");
		assertThat(document.at("/components/schemas").has("ObjectMessage")).isTrue();
	}

	@Test
	void versionIsTheContractVersionAsAQuotedString() {
		final var version = document.at("/info/version");

		// Unquoted, a version such as 1.10 reads back as the number 1.1 for every consumer
		assertThat(version.isString()).isTrue();
		assertThat(version.asString()).isEqualTo(ObjectMessage.CONTRACT_VERSION);
	}
}
