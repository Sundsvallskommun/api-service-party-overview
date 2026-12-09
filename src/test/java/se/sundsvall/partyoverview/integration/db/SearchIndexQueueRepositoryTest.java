package se.sundsvall.partyoverview.integration.db;

import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;

import static java.time.ZoneOffset.ofHours;
import static java.time.temporal.ChronoUnit.MILLIS;
import static java.util.UUID.randomUUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;

@DataJpaTest
@AutoConfigureTestDatabase(replace = NONE)
@ActiveProfiles("junit")
class SearchIndexQueueRepositoryTest {

	@Autowired
	private SearchIndexQueueRepository searchIndexQueueRepository;

	@Autowired
	private EntityManager entityManager;

	@Test
	void markAddsCustomer() {
		final var customerId = randomUUID().toString();
		final var created = OffsetDateTime.now(ofHours(3)).truncatedTo(MILLIS);

		searchIndexQueueRepository.mark(customerId, true, created);
		entityManager.clear();

		final var stored = searchIndexQueueRepository.findById(customerId).orElseThrow();
		assertThat(stored.getVersion()).isZero();
		assertThat(stored.getAttempts()).isZero();
		assertThat(stored.isPrioritized()).isTrue();
		assertThat(stored.getCreated()).isAtSameInstantAs(created);
	}

	@Test
	void markOfMarkedCustomerRaisesVersionAndResetsAttempts() {
		final var customerId = randomUUID().toString();
		final var created = OffsetDateTime.now().truncatedTo(MILLIS);
		searchIndexQueueRepository.mark(customerId, false, created);
		entityManager.createNativeQuery("update search_index_queue set attempts = 3 where customer_id = ?1").setParameter(1, customerId).executeUpdate();

		searchIndexQueueRepository.mark(customerId, false, created.plusMinutes(5));
		searchIndexQueueRepository.mark(customerId, false, created.plusMinutes(10));
		entityManager.clear();

		final var stored = searchIndexQueueRepository.findById(customerId).orElseThrow();
		assertThat(stored.getVersion()).isEqualTo(2);
		assertThat(stored.getAttempts()).isZero();
		assertThat(stored.isPrioritized()).isFalse();
		assertThat(stored.getCreated()).isAtSameInstantAs(created);
	}

	@Test
	void prioritizedMarkIsKept() {
		final var prioritizedFirst = randomUUID().toString();
		final var prioritizedLast = randomUUID().toString();
		final var created = OffsetDateTime.now().truncatedTo(MILLIS);

		searchIndexQueueRepository.mark(prioritizedFirst, true, created);
		searchIndexQueueRepository.mark(prioritizedFirst, false, created);
		searchIndexQueueRepository.mark(prioritizedLast, false, created);
		searchIndexQueueRepository.mark(prioritizedLast, true, created);
		entityManager.clear();

		assertThat(searchIndexQueueRepository.findById(prioritizedFirst).orElseThrow().isPrioritized()).isTrue();
		assertThat(searchIndexQueueRepository.findById(prioritizedLast).orElseThrow().isPrioritized()).isTrue();
	}
}
