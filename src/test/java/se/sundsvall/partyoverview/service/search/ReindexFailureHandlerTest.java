package se.sundsvall.partyoverview.service.search;

import java.net.ConnectException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.hibernate.search.engine.common.EntityReference;
import org.hibernate.search.mapper.pojo.massindexing.MassIndexingEntityFailureContext;
import org.hibernate.search.mapper.pojo.massindexing.MassIndexingFailureContext;
import org.hibernate.search.util.common.SearchException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReindexFailureHandlerTest {

	private final List<String> marked = new ArrayList<>();
	private final AtomicInteger stops = new AtomicInteger();
	private final ReindexFailureHandler handler = new ReindexFailureHandler(marked::add, stops::incrementAndGet);

	@Test
	void putsACustomerThatCannotBeIndexedInTheQueueWithoutFailingTheJob() {
		handler.handle(entityFailure(new IllegalArgumentException("A namespace that is not 2 to 32 letters"), "c1", "c2"));

		assertThat(marked).containsExactly("c1", "c2");
		assertThat(handler.failedCustomers()).isEqualTo(2);
		assertThat(handler.failed()).isFalse();
		assertThat(stops).hasValue(0);
	}

	@Test
	void failsAndStopsTheJobWhenOpenSearchCannotBeUsed() {
		handler.handle(entityFailure(new SearchException("HSEARCH400588: Call to the bulk REST API failed", new ConnectException("refused")), "c1"));

		assertThat(marked).isEmpty();
		assertThat(handler.failed()).isTrue();
		assertThat(stops).hasValue(1);
	}

	@Test
	void failsTheJobWhenAFailureNamesNoCustomer() {
		handler.handle(entityFailure(new IllegalStateException("failed")));

		assertThat(marked).isEmpty();
		assertThat(handler.failed()).isTrue();
	}

	@Test
	void failsTheJobWhenACustomerCannotBePutInTheQueue() {
		final var failing = new ReindexFailureHandler(_ -> {
			throw new IllegalStateException("database");
		}, stops::incrementAndGet);

		failing.handle(entityFailure(new IllegalArgumentException("broken"), "c1"));

		assertThat(failing.failedCustomers()).isZero();
		assertThat(failing.failed()).isTrue();
		assertThat(stops).hasValue(1);
	}

	@Test
	void failsAndStopsTheJobOnceOnAnyOtherFailure() {
		handler.handle(failure(new IllegalStateException("failed")));
		handler.handle(failure(new IllegalStateException("failed again")));

		assertThat(handler.failed()).isTrue();
		assertThat(handler.failedCustomers()).isZero();
		assertThat(stops).hasValue(1);
	}

	@Test
	void doesNotStopTheJobOnceClosed() {
		handler.close();

		handler.handle(failure(new IllegalStateException("failed")));

		assertThat(handler.failed()).isTrue();
		assertThat(stops).hasValue(0);
	}

	static MassIndexingEntityFailureContext entityFailure(final Throwable throwable, final String... customerIds) {
		final var builder = MassIndexingEntityFailureContext.builder();
		builder.throwable(throwable);
		builder.failingOperation("indexing");
		for (final var customerId : customerIds) {
			final var reference = mock(EntityReference.class);
			when(reference.id()).thenReturn(customerId);
			builder.failingEntityReference(reference);
		}
		return builder.build();
	}

	static MassIndexingFailureContext failure(final Throwable throwable) {
		final var builder = MassIndexingFailureContext.builder();
		builder.throwable(throwable);
		builder.failingOperation("loading");
		return builder.build();
	}
}
