package se.sundsvall.partyoverview.service.search;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SearchIndexRelayTriggerTest {

	private static final Duration LOCK_AT_MOST_FOR = Duration.ofMinutes(5);

	@Mock
	private SearchIndexRelay relay;

	@Mock
	private SearchAvailability availability;

	@Mock
	private LockProvider lockProvider;

	@Mock
	private SimpleLock lock;

	private SearchIndexRelayTrigger trigger;

	@BeforeEach
	void setup() {
		trigger = new SearchIndexRelayTrigger(relay, availability, lockProvider, LOCK_AT_MOST_FOR);
	}

	@AfterEach
	void tearDown() {
		trigger.shutdown();
	}

	@Test
	void runsTheRelayWithTheLockAfterTheCommit() {
		when(availability.isEnabled()).thenReturn(true);
		when(lockProvider.lock(any())).thenReturn(Optional.of(lock));

		trigger.runAfterCommit();

		await().atMost(5, SECONDS).untilAsserted(() -> verify(lock).unlock());
		verify(relay).run();
		final var configuration = ArgumentCaptor.forClass(LockConfiguration.class);
		verify(lockProvider).lock(configuration.capture());
		assertThat(configuration.getValue().getName()).isEqualTo(SearchIndexRelay.LOCK_NAME);
		assertThat(configuration.getValue().getLockAtMostUntil()).isEqualTo(configuration.getValue().getLockAtLeastUntil().plus(LOCK_AT_MOST_FOR));
	}

	@Test
	void skipsTheRunWhileTheRelayIsPausedAfterAnOutage() {
		when(relay.isPausedAfterOutage()).thenReturn(true);

		trigger.runWithLock();

		verifyNoInteractions(lockProvider);
		verify(relay, never()).run();
	}

	@Test
	void skipsTheRunWhenTheLockIsTaken() {
		when(lockProvider.lock(any())).thenReturn(Optional.empty());

		trigger.runWithLock();

		verify(relay, never()).run();
	}

	@Test
	void releasesTheLockAndThrowsNothingWhenTheRelayFails() {
		when(lockProvider.lock(any())).thenReturn(Optional.of(lock));
		doThrow(new IllegalStateException("failed")).when(relay).run();

		assertThatNoException().isThrownBy(trigger::runWithLock);

		verify(lock).unlock();
	}

	@Test
	void shutdownStopsARunningRelayAndReleasesTheLockWithTheInterruptCleared() throws InterruptedException {
		when(availability.isEnabled()).thenReturn(true);
		when(lockProvider.lock(any())).thenReturn(Optional.of(lock));
		final var running = new CountDownLatch(1);
		final var neverReleased = new CountDownLatch(1);
		doAnswer(_ -> {
			running.countDown();
			try {
				neverReleased.await();
			} catch (final InterruptedException _) {
				// The relay stops with the interrupt still set, as it checks it between its writes
				Thread.currentThread().interrupt();
			}
			return null;
		}).when(relay).run();
		final var interruptedOnUnlock = new AtomicBoolean(true);
		doAnswer(_ -> {
			interruptedOnUnlock.set(Thread.currentThread().isInterrupted());
			return null;
		}).when(lock).unlock();
		trigger.runAfterCommit();
		assertThat(running.await(5, SECONDS)).isTrue();

		trigger.shutdown();

		verify(lock).unlock();
		assertThat(interruptedOnUnlock).isFalse();
	}

	@Test
	void doesNothingWhenTheSearchIsTurnedOff() {
		trigger.runAfterCommit();

		verify(availability).isEnabled();
		verifyNoInteractions(lockProvider, relay);
	}
}
