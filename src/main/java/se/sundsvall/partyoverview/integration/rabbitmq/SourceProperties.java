package se.sundsvall.partyoverview.integration.rabbitmq;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The sources that publish to party-overview, bound from {@code integration.sources}.
 * <p>
 * Each entry maps a source name to party-overview's own queue for that source. The queue is bound to the exchange that
 * the source publishes to. The name is the value of the {@code cloudEvents:source} header of the messages on the queue.
 * <p>
 * {@code LEGAL_ENTITY} and {@code REST} are reserved for the contact rows, so they cannot name a source regardless of
 * case. The {@code source} column of the contact rows uses the server's collation, which normally ignores case, so two
 * source names cannot differ only in case.
 * <p>
 * The source of a message is looked up from the queue it arrived on, so two sources cannot share a queue. Queue names
 * that differ only in case are refused too, since such names only cause confusion (RabbitMQ itself treats them as
 * different queues).
 *
 * @param sources source name to queue name
 */
@Validated
@ConfigurationProperties("integration")
public record SourceProperties(@NotEmpty Map<String, @NotBlank String> sources) {

	private static final List<String> RESERVED_NAMES = List.of("LEGAL_ENTITY", "REST");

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
		return sources.keySet().stream()
			.noneMatch(source -> RESERVED_NAMES.stream().anyMatch(source::equalsIgnoreCase));
	}

	@AssertTrue(message = "Source names must differ in more than case")
	public boolean isWithoutNamesDifferingOnlyInCase() {
		return sources.keySet().stream()
			.map(source -> source.toLowerCase(Locale.ROOT))
			.distinct()
			.count() == sources.size();
	}

	@AssertTrue(message = "Queue names must differ in more than case")
	public boolean isWithoutQueuesDifferingOnlyInCase() {
		return sources.values().stream()
			.map(queue -> queue.toLowerCase(Locale.ROOT))
			.distinct()
			.count() == sources.size();
	}
}
