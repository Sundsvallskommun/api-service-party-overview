package se.sundsvall.partyoverview.service.util;

import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.json.JsonMapper;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class MergePatchUtilTest {

	private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

	/**
	 * The examples in appendix A of RFC 7396.
	 */
	@ParameterizedTest
	@MethodSource("rfcExamples")
	void apply(final String target, final String patch, final String expected) {
		final var targetNode = JSON_MAPPER.readTree(target);

		final var result = MergePatchUtil.apply(targetNode, JSON_MAPPER.readTree(patch));

		assertThatJson(result.toString()).isEqualTo(expected);
		assertThat(targetNode).isEqualTo(JSON_MAPPER.readTree(target));
	}

	private static Stream<Arguments> rfcExamples() {
		return Stream.of(
			arguments("{\"a\":\"b\"}", "{\"a\":\"c\"}", "{\"a\":\"c\"}"),
			arguments("{\"a\":\"b\"}", "{\"b\":\"c\"}", "{\"a\":\"b\",\"b\":\"c\"}"),
			arguments("{\"a\":\"b\"}", "{\"a\":null}", "{}"),
			arguments("{\"a\":\"b\",\"b\":\"c\"}", "{\"a\":null}", "{\"b\":\"c\"}"),
			arguments("{\"a\":[\"b\"]}", "{\"a\":\"c\"}", "{\"a\":\"c\"}"),
			arguments("{\"a\":\"c\"}", "{\"a\":[\"b\"]}", "{\"a\":[\"b\"]}"),
			arguments("{\"a\":{\"b\":\"c\"}}", "{\"a\":{\"b\":\"d\",\"c\":null}}", "{\"a\":{\"b\":\"d\"}}"),
			arguments("{\"a\":[{\"b\":\"c\"}]}", "{\"a\":[1]}", "{\"a\":[1]}"),
			arguments("[\"a\",\"b\"]", "[\"c\",\"d\"]", "[\"c\",\"d\"]"),
			arguments("{\"a\":\"b\"}", "[\"c\"]", "[\"c\"]"),
			arguments("{\"a\":\"foo\"}", "null", "null"),
			arguments("{\"a\":\"foo\"}", "\"bar\"", "\"bar\""),
			arguments("{\"e\":null}", "{\"a\":1}", "{\"e\":null,\"a\":1}"),
			arguments("[1,2]", "{\"a\":\"b\",\"c\":null}", "{\"a\":\"b\"}"),
			arguments("{}", "{\"a\":{\"bb\":{\"ccc\":null}}}", "{\"a\":{\"bb\":{}}}"));
	}
}
