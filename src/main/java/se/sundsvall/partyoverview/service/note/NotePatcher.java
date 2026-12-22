package se.sundsvall.partyoverview.service.note;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.util.Set;
import org.springframework.stereotype.Component;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.api.model.Note;
import se.sundsvall.partyoverview.service.util.MergePatchUtil;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Applies a JSON Merge Patch to a note (§6.1).
 */
@Component
public class NotePatcher {

	private static final Set<String> PATCHABLE_FIELDS = Set.of("subject", "body");

	private final JsonMapper jsonMapper;
	private final Validator validator;

	public NotePatcher(final JsonMapper jsonMapper, final Validator validator) {
		this.jsonMapper = jsonMapper;
		this.validator = validator;
	}

	/**
	 * Applies the patch's {@code subject} and {@code body} to the note, and validates the result as a new note. The other
	 * members of the patch are ignored.
	 *
	 * @param  note                         the note
	 * @param  patch                        the patch, a JSON object
	 * @return                              the patched note, with only the fields that can be patched
	 * @throws ThrowableProblem             400 when a member has the wrong type
	 * @throws ConstraintViolationException when the patched note is not valid, which gives 400
	 */
	public Note patch(final Note note, final JsonNode patch) {
		final ObjectNode changes = jsonMapper.createObjectNode();
		PATCHABLE_FIELDS.stream().filter(patch::has).forEach(field -> changes.set(field, patch.get(field)));
		final Note patched;
		try {
			final ObjectNode stored = jsonMapper.valueToTree(note);
			stored.retain(PATCHABLE_FIELDS);
			patched = jsonMapper.treeToValue(MergePatchUtil.apply(stored, changes), Note.class);
		} catch (final JacksonException _) {
			throw Problem.badRequest("The patch has a member with the wrong type");
		}
		final var violations = validator.validate(patched);
		if (!violations.isEmpty()) {
			throw new ConstraintViolationException(violations);
		}
		return patched;
	}
}
