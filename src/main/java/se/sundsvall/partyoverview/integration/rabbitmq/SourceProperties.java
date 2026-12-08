package se.sundsvall.partyoverview.integration.rabbitmq;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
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

	private static final String LEGAL_ENTITY = "LEGAL_ENTITY";
	private static final String REST = "REST";

	@AssertTrue(message = "LEGAL_ENTITY and REST are reserved for the contact rows and cannot name a source")
	public boolean isWithoutReservedNames() {
		if (sources == null) {
			return true;
		}
		return sources.keySet().stream()
			.noneMatch(source -> LEGAL_ENTITY.equalsIgnoreCase(source) || REST.equalsIgnoreCase(source));
	}

	@AssertTrue(message = "Source names must differ in more than case")
	public boolean isWithoutNamesDifferingOnlyInCase() {
		if (sources == null) {
			return true;
		}
		return sources.keySet().stream()
			.map(source -> source.toLowerCase(Locale.ROOT))
			.distinct()
			.count() == sources.size();
	}

	@AssertTrue(message = "Queue names must differ in more than case")
	public boolean isWithoutQueuesDifferingOnlyInCase() {
		if (sources == null) {
			return true;
		}
		return sources.values().stream()
			.map(queue -> queue.toLowerCase(Locale.ROOT))
			.distinct()
			.count() == sources.size();
	}
}
