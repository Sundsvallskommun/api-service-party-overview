package se.sundsvall.partyoverview.integration.rabbitmq;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import static se.sundsvall.partyoverview.integration.db.model.ContactSource.LEGAL_ENTITY;
import static se.sundsvall.partyoverview.integration.db.model.ContactSource.REST;

/**
 * The sources that publish to party-overview, bound from {@code integration.sources}.
 * <p>
 * Each entry maps a source name to party-overview's own queue for that source. The queue is bound to the exchange that
 * the source publishes to. The name is the value of the {@code cloudEvents:source} header of the messages on the queue.
 * <p>
 * A name is upper case letters, digits and underscores, starts with a letter and has at most 64 characters, as the
 * {@code source} columns. Spring Boot lower-cases map keys bound from environment variables, so a source set that way
 * stops startup instead of never matching {@code cloudEvents:source}. {@code LEGAL_ENTITY} and {@code REST} are
 * reserved for the contact rows, so they cannot name a source.
 * <p>
 * The source of a message is looked up from the queue it arrived on, so two sources cannot share a queue. Queue names
 * that differ only in case are refused too, since such names only cause confusion (RabbitMQ itself treats them as
 * different queues).
 *
 * @param sources source name to queue name
 */
@Validated
@ConfigurationProperties("integration")
public record SourceProperties(@NotEmpty Map<@Pattern(regexp = SourceProperties.SOURCE_NAME) String, @NotBlank String> sources) {

	/**
	 * What a source name looks like, here and in the API.
	 */
	public static final String SOURCE_NAME = "^[A-Z][A-Z0-9_]{0,63}$";

	private static final List<String> RESERVED_NAMES = List.of(LEGAL_ENTITY, REST);

	/**
	 * Binds a missing {@code integration.sources} as an empty map, which {@code @NotEmpty} rejects, so the checks below
	 * never see {@code null}.
	 */
	public SourceProperties {
		if (sources == null) {
			sources = Map.of();
		}
	}

	@AssertTrue(message = "LEGAL_ENTITY and REST are reserved for the contact rows and cannot name a source")
	public boolean isWithoutReservedNames() {
		return Collections.disjoint(sources.keySet(), RESERVED_NAMES);
	}

	@AssertTrue(message = "Two sources cannot have the same queue, in any letter case")
	public boolean isWithoutSharedQueues() {
		return sources.values().stream()
			.map(queue -> queue.toLowerCase(Locale.ROOT))
			.distinct()
			.count() == sources.size();
	}
}
