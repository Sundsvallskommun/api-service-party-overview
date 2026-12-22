package se.sundsvall.partyoverview.service.search;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.domain.Limit;
import se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository;
import se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository.QueuedCustomer;
import se.sundsvall.partyoverview.integration.db.transaction.DeadlockRetry;
import se.sundsvall.partyoverview.service.configuration.SearchProperties;
import se.sundsvall.partyoverview.service.search.exception.SearchIndexOutageException;
import se.sundsvall.partyoverview.service.search.exception.SearchIndexRejectedException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith({
	MockitoExtension.class, OutputCaptureExtension.class
})
@MockitoSettings(strictness = Strictness.LENIENT)
class SearchIndexRelayTest {

	private static final String OUTAGE_STARTED = "The relay stopped, and the queue is left as it is until it can be written";
	private static final String OUTAGE_OVER = "The relay can write to the search index again";
	private static final int BATCH_SIZE = 3;
	private static final Duration MAXIMUM_RUN_TIME = Duration.ofMinutes(4);
	private static final Duration LOCK_AT_MOST_FOR = Duration.ofMinutes(5);
	private static final Duration PAUSE_AFTER_OUTAGE = Duration.ofSeconds(10);
	private static final Instant START = Instant.parse("2026-12-18T10:00:00Z");

	@Mock
	private SearchIndexQueueRepository repository;

	@Mock
	private SearchIndexWriter writer;

	@Mock
	private SearchAvailability availability;

	@Mock
	private DeadlockRetry deadlockRetry;

	@Mock
	private Clock clock;

	private SearchIndexRelay relay;

	private final List<Collection<String>> writes = new ArrayList<>();

	@BeforeEach
	void setup() {
		relay = new SearchIndexRelay(repository, writer, availability, deadlockRetry,
			new SearchProperties(Duration.ofSeconds(5), new SearchProperties.Relay(BATCH_SIZE, MAXIMUM_RUN_TIME, PAUSE_AFTER_OUTAGE, Duration.ofHours(1)), new SearchProperties.Reindex(Duration.ofMinutes(5))), clock, LOCK_AT_MOST_FOR);
		when(availability.isEnabled()).thenReturn(true);
		when(clock.instant()).thenReturn(START);
		when(deadlockRetry.execute(any())).thenAnswer(invocation -> ((Supplier<?>) invocation.getArgument(0)).get());
		doAnswer(invocation -> writes.add(List.copyOf(invocation.<Collection<String>>getArgument(0)))).when(writer).write(anyCollection());
	}

	@Test
	void writesThePrioritizedRowsBeforeTheOthersAndDeletesThemByVersion() {
		when(repository.findByPrioritizedAndAttemptsLessThanOrderByCreated(true, 5, Limit.of(3))).thenReturn(List.of(row("c", 1)));
		when(repository.findByPrioritizedAndAttemptsLessThanOrderByCreated(false, 5, Limit.of(2))).thenReturn(List.of(row("b", 2)));

		relay.run();

		assertThat(writes).containsExactly(List.of("c", "b"));
		final var order = inOrder(repository);
		order.verify(repository).deleteByCustomerIdAndVersion("b", 2);
		order.verify(repository).deleteByCustomerIdAndVersion("c", 1);
		verify(repository, never()).incrementAttempts(anyString(), anyLong());
	}

	@Test
	void writesBatchesUntilTheQueueIsEmpty() {
		when(repository.findByPrioritizedAndAttemptsLessThanOrderByCreated(true, 5, Limit.of(3))).thenReturn(List.of(row("a", 0), row("b", 0), row("c", 0)), List.of());
		when(repository.findByPrioritizedAndAttemptsLessThanOrderByCreated(false, 5, Limit.of(3))).thenReturn(List.of(row("d", 0)));

		relay.run();

		assertThat(writes).containsExactly(List.of("a", "b", "c"), List.of("d"));
	}

	@Test
	void stopsAfterTheMaximumRunTime() {
		when(clock.instant()).thenReturn(START, START, START.plus(MAXIMUM_RUN_TIME));
		when(repository.findByPrioritizedAndAttemptsLessThanOrderByCreated(true, 5, Limit.of(3))).thenReturn(List.of(row("a", 0), row("b", 0), row("c", 0)));

		relay.run();

		assertThat(writes).containsExactly(List.of("a", "b", "c"));
	}

	@Test
	void stopsWithoutChangingTheRowsWhenOpenSearchCannotBeUsed() {
		when(repository.findByPrioritizedAndAttemptsLessThanOrderByCreated(true, 5, Limit.of(3))).thenReturn(List.of(row("a", 0), row("b", 0), row("c", 0)));
		doAnswer(_ -> {
			throw new SearchIndexOutageException("IOException");
		}).when(writer).write(anyCollection());

		assertThat(relay.run()).contains("The search index could not be written to: IOException");

		verify(repository, never()).deleteByCustomerIdAndVersion(anyString(), anyLong());
		verify(repository, never()).incrementAttempts(anyString(), anyLong());
		verifyNoInteractions(deadlockRetry);
	}

	@Test
	void logsAnOutageWhenItStartsAndWhenItIsOver(final CapturedOutput output) {
		when(repository.findByPrioritizedAndAttemptsLessThanOrderByCreated(true, 5, Limit.of(3))).thenReturn(List.of(row("a", 0)));
		failWithAnOutage();

		relay.run();
		relay.run();
		relay.run();

		assertThat(output).containsOnlyOnce(OUTAGE_STARTED).doesNotContain(OUTAGE_OVER);

		doNothing().when(writer).write(anyCollection());
		relay.run();
		relay.run();

		assertThat(output).containsOnlyOnce(OUTAGE_OVER);

		failWithAnOutage();
		relay.run();

		assertThat(output.getOut().split(OUTAGE_STARTED, -1)).hasSize(3);
	}

	@Test
	void anInterruptedRunDoesNotEndAnOutage(final CapturedOutput output) {
		when(repository.findByPrioritizedAndAttemptsLessThanOrderByCreated(true, 5, Limit.of(3))).thenReturn(List.of(row("a", 0)));
		failWithAnOutage();
		relay.run();

		Thread.currentThread().interrupt();
		try {
			relay.run();
		} finally {
			assertThat(Thread.interrupted()).isTrue();
		}

		assertThat(output).doesNotContain(OUTAGE_OVER);
	}

	private void failWithAnOutage() {
		doAnswer(_ -> {
			throw new SearchIndexOutageException("IOException");
		}).when(writer).write(anyCollection());
	}

	@Test
	void anOutagePausesTheRunsAfterCommitForAWhile() {
		when(repository.findByPrioritizedAndAttemptsLessThanOrderByCreated(true, 5, Limit.of(3))).thenReturn(List.of(row("a", 0)));
		doAnswer(_ -> {
			throw new SearchIndexOutageException("IOException");
		}).when(writer).write(anyCollection());
		assertThat(relay.isPausedAfterOutage()).isFalse();

		relay.run();

		assertThat(relay.isPausedAfterOutage()).isTrue();
		when(clock.instant()).thenReturn(START.plus(PAUSE_AFTER_OUTAGE));
		assertThat(relay.isPausedAfterOutage()).isFalse();
	}

	@Test
	void aFailureToReadTheQueuePausesTheRunsAfterCommitAndIsThrown() {
		final var failure = new DataAccessResourceFailureException("database");
		when(repository.findByPrioritizedAndAttemptsLessThanOrderByCreated(true, 5, Limit.of(3))).thenThrow(failure);

		assertThatThrownBy(relay::run).isSameAs(failure);

		assertThat(relay.isPausedAfterOutage()).isTrue();
	}

	@Test
	void aRunThatEndsOtherwiseDoesNotPause() {
		when(repository.findByPrioritizedAndAttemptsLessThanOrderByCreated(true, 5, Limit.of(3))).thenReturn(List.of(row("a", 0)));
		doAnswer(_ -> {
			throw new SearchIndexRejectedException("status 400");
		}).when(writer).write(anyCollection());

		assertThat(relay.run()).isEmpty();

		verify(repository).incrementAttempts("a", 0);
		assertThat(relay.isPausedAfterOutage()).isFalse();
	}

	@Test
	void writesTheRowsOneByOneWhenADocumentIsRejectedAndCountsAnAttemptOnTheRejectedRowOnly() {
		when(repository.findByPrioritizedAndAttemptsLessThanOrderByCreated(true, 5, Limit.of(3))).thenReturn(List.of(row("a", 4), row("b", 7), row("c", 0)));
		doAnswer(invocation -> {
			final Collection<String> ids = invocation.getArgument(0);
			writes.add(List.copyOf(ids));
			if (ids.contains("b")) {
				throw new SearchIndexRejectedException("SearchException, status 400");
			}
			return null;
		}).when(writer).write(anyCollection());

		relay.run();

		// A full batch with a rejected row ends the run, so that the row is tried again by a later run
		assertThat(writes).containsExactly(List.of("a", "b", "c"), List.of("a"), List.of("b"), List.of("c"));
		verify(repository).deleteByCustomerIdAndVersion("a", 4);
		verify(repository).incrementAttempts("b", 7);
		verify(repository).deleteByCustomerIdAndVersion("c", 0);
		verify(repository, never()).deleteByCustomerIdAndVersion("b", 7);
	}

	@Test
	void stopsWritingOneByOneWhenOpenSearchCannotBeUsed() {
		when(repository.findByPrioritizedAndAttemptsLessThanOrderByCreated(true, 5, Limit.of(3))).thenReturn(List.of(row("a", 0), row("b", 0), row("c", 0)));
		doAnswer(invocation -> {
			final Collection<String> ids = invocation.getArgument(0);
			writes.add(List.copyOf(ids));
			throw ids.size() > 1 ? new SearchIndexRejectedException("status 400") : new SearchIndexOutageException("IOException");
		}).when(writer).write(anyCollection());

		assertThat(relay.run()).contains("The search index could not be written to: IOException");

		assertThat(writes).containsExactly(List.of("a", "b", "c"), List.of("a"));
		verify(repository, never()).incrementAttempts(anyString(), anyLong());
		verify(repository, never()).deleteByCustomerIdAndVersion(anyString(), anyLong());
	}

	@Test
	void stopsWritingOneByOneAfterTheMaximumRunTime() {
		when(clock.instant()).thenReturn(START, START, START.plus(MAXIMUM_RUN_TIME));
		when(repository.findByPrioritizedAndAttemptsLessThanOrderByCreated(true, 5, Limit.of(3))).thenReturn(List.of(row("a", 0), row("b", 0)));
		when(repository.findByPrioritizedAndAttemptsLessThanOrderByCreated(false, 5, Limit.of(1))).thenReturn(List.of());
		doAnswer(invocation -> {
			writes.add(List.copyOf(invocation.<Collection<String>>getArgument(0)));
			throw new SearchIndexRejectedException("status 400");
		}).when(writer).write(anyCollection());

		relay.run();

		assertThat(writes).containsExactly(List.of("a", "b"));
		verify(repository, never()).incrementAttempts(anyString(), anyLong());
	}

	@Test
	void stopsBeforeTheNextBatchWhenInterrupted() {
		when(repository.findByPrioritizedAndAttemptsLessThanOrderByCreated(true, 5, Limit.of(3))).thenReturn(List.of(row("a", 0), row("b", 0), row("c", 0)));
		doAnswer(invocation -> {
			writes.add(List.copyOf(invocation.<Collection<String>>getArgument(0)));
			Thread.currentThread().interrupt();
			return null;
		}).when(writer).write(anyCollection());

		try {
			relay.run();
		} finally {
			assertThat(Thread.interrupted()).isTrue();
		}

		assertThat(writes).containsExactly(List.of("a", "b", "c"));
		verify(repository).findByPrioritizedAndAttemptsLessThanOrderByCreated(true, 5, Limit.of(3));
		verify(repository).deleteByCustomerIdAndVersion("c", 0);
	}

	@Test
	void stopsWritingOneByOneWhenInterrupted() {
		when(repository.findByPrioritizedAndAttemptsLessThanOrderByCreated(true, 5, Limit.of(3))).thenReturn(List.of(row("a", 0), row("b", 0)));
		when(repository.findByPrioritizedAndAttemptsLessThanOrderByCreated(false, 5, Limit.of(1))).thenReturn(List.of());
		doAnswer(invocation -> {
			final var customerIds = List.copyOf(invocation.<Collection<String>>getArgument(0));
			writes.add(customerIds);
			if (customerIds.size() > 1) {
				throw new SearchIndexRejectedException("status 400");
			}
			Thread.currentThread().interrupt();
			return null;
		}).when(writer).write(anyCollection());

		try {
			relay.run();
		} finally {
			assertThat(Thread.interrupted()).isTrue();
		}

		assertThat(writes).containsExactly(List.of("a", "b"), List.of("a"));
		verify(repository).deleteByCustomerIdAndVersion("a", 0);
		verify(repository, never()).deleteByCustomerIdAndVersion("b", 0);
	}

	@Test
	void needsARunTimeThatIsShorterThanTheLock() {
		final var properties = new SearchProperties(Duration.ofSeconds(5), new SearchProperties.Relay(BATCH_SIZE, LOCK_AT_MOST_FOR, PAUSE_AFTER_OUTAGE, Duration.ofHours(1)), new SearchProperties.Reindex(Duration.ofMinutes(5)));

		assertThatIllegalStateException().isThrownBy(() -> new SearchIndexRelay(repository, writer, availability, deadlockRetry, properties, clock, LOCK_AT_MOST_FOR));
	}

	@Test
	void doesNothingWhenTheSearchIsTurnedOff() {
		when(availability.isEnabled()).thenReturn(false);

		relay.run();

		verifyNoInteractions(repository, writer, deadlockRetry);
	}

	private static QueuedCustomer row(final String customerId, final long version) {
		return new QueuedCustomer() {

			@Override
			public String getCustomerId() {
				return customerId;
			}

			@Override
			public long getVersion() {
				return version;
			}
		};
	}
}
