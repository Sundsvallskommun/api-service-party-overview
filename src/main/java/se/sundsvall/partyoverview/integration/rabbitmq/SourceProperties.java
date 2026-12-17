package se.sundsvall.partyoverview.integration.rabbitmq;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import se.sundsvall.partyoverview.integration.db.model.ContactSource;

/**
 * The sources' queue and the sources that party-overview applies, bound from {@code integration}.
 * <p>
 * Every source publishes on the shared exchange {@code api-fabriken.crm-object}, and party-overview reads all of them
 * from the one queue in {@code integration.queue}. A source is named by the {@code cloudEvents:source} header of its
 * messages, and a message from a source that is not in {@code integration.sources} is skipped.
 * <p>
 * A name is upper case letters, digits and underscores, starts with a letter and has at most 64 characters, as the
 * {@code source} columns. {@code LEGAL_ENTITY} and {@code REST} are reserved for the contact rows, so they cannot
 * name a source, and the same source cannot be listed twice. A list set in environment variables, such as
 * {@code INTEGRATION_SOURCES_0}, replaces the whole list.
 *
 * @param queue            the sources' queue
 * @param sources          the names of the sources, as in {@code cloudEvents:source}
 * @param deadLetterSuffix what the name of a queue's dead letter queue adds to the queue's name
 */
@Validated
@ConfigurationProperties("integration")
public record SourceProperties(@NotBlank String queue, @NotEmpty List<@Pattern(regexp = SourceProperties.SOURCE_NAME) String> sources, @NotBlank String deadLetterSuffix) {

	/**
	 * The longest a source name may be, as the {@code source} columns.
	 */
	public static final int SOURCE_NAME_LENGTH = 64;

	/**
	 * What a source name looks like, here and in the API.
	 */
	public static final String SOURCE_NAME = "^[A-Z][A-Z0-9_]{0," + (SOURCE_NAME_LENGTH - 1) + "}$";

	/**
	 * Binds a missing {@code integration.sources} as an empty list, which {@code @NotEmpty} rejects, so the checks below
	 * never see {@code null}.
	 */
	public SourceProperties {
		if (sources == null) {
			sources = List.of();
		}
	}

	@AssertTrue(message = "LEGAL_ENTITY and REST are reserved for the contact rows and cannot name a source")
	public boolean isWithoutReservedNames() {
		return Collections.disjoint(sources, ContactSource.ALL);
	}

	@AssertTrue(message = "The same source cannot be listed twice")
	public boolean isWithoutDuplicates() {
		return new HashSet<>(sources).size() == sources.size();
	}
}
