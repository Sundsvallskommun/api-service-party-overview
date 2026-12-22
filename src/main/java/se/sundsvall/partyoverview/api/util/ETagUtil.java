package se.sundsvall.partyoverview.api.util;

import java.util.stream.Collectors;
import org.springframework.http.ETag;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.service.model.IfMatch;

import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.springframework.http.HttpStatus.PRECONDITION_REQUIRED;

/**
 * The version of a note as a strong ETag, and the {@code If-Match} header that a change must have (§6.1).
 */
public final class ETagUtil {

	private ETagUtil() {}

	/**
	 * @param  version the version
	 * @return         the version as a strong ETag, such as {@code "3"}
	 */
	public static String of(final long version) {
		return "\"" + version + "\"";
	}

	/**
	 * Parses the header as a list of ETags, strong or weak. An entry that is no ETag is left out, so a header without any
	 * ETag matches no version.
	 *
	 * @param  header           the header, or null when it is missing
	 * @return                  the tags
	 * @throws ThrowableProblem 428 when the header is missing or blank, or has only {@code *}, which would match any
	 *                          version
	 */
	public static IfMatch ifMatch(final String header) {
		if (isBlank(header)) {
			throw Problem.valueOf(PRECONDITION_REQUIRED, "If-Match with the ETag from the latest read is required");
		}
		final var etags = ETag.parse(header);
		if (!etags.isEmpty() && etags.stream().allMatch(ETag::isWildcard)) {
			throw Problem.valueOf(PRECONDITION_REQUIRED, "If-Match must have the ETag from the latest read, not *");
		}
		return new IfMatch(etags.stream()
			.filter(etag -> !etag.isWildcard())
			.map(ETag::tag)
			.collect(Collectors.toSet()));
	}
}
