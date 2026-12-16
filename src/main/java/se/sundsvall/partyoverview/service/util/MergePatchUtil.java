package se.sundsvall.partyoverview.service.util;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Applies a JSON Merge Patch according to RFC 7396.
 */
public final class MergePatchUtil {

	private MergePatchUtil() {}

	/**
	 * A member of the patch that is missing leaves the target's member as it is, {@code null} removes it, an object is
	 * merged with the target's member in the same way and any other value, also a list, replaces it. A patch that is no
	 * object replaces the whole target.
	 *
	 * @param  target the stored document, which is not changed
	 * @param  patch  the patch
	 * @return        the patched document
	 */
	public static JsonNode apply(final JsonNode target, final JsonNode patch) {
		if (!patch.isObject()) {
			return patch.deepCopy();
		}
		final ObjectNode result = target != null && target.isObject() ? (ObjectNode) target.deepCopy() : ((ObjectNode) patch).objectNode();
		for (final var name : patch.propertyNames()) {
			final var value = patch.get(name);
			if (value.isNull()) {
				result.remove(name);
			} else {
				result.set(name, apply(result.get(name), value));
			}
		}
		return result;
	}
}
