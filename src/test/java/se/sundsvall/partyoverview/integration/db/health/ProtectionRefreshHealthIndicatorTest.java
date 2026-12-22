package se.sundsvall.partyoverview.integration.db.health;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.boot.health.contributor.Status.DOWN;
import static org.springframework.boot.health.contributor.Status.UP;

@ExtendWith(MockitoExtension.class)
class ProtectionRefreshHealthIndicatorTest {

	private static final Instant NOW = Instant.parse("2026-12-17T06:00:00Z");
	/** The limit for both checked and created: 30 hours before now */
	private static final OffsetDateTime LIMIT = OffsetDateTime.parse("2026-12-16T00:00:00Z");

	@Mock
	private RegistryPersonRepository registryPersonRepositoryMock;

	@Captor
	private ArgumentCaptor<OffsetDateTime> checkedBefore;

	@Captor
	private ArgumentCaptor<OffsetDateTime> createdBefore;

	private ProtectionRefreshHealthIndicator healthIndicator() {
		return new ProtectionRefreshHealthIndicator(registryPersonRepositoryMock, Duration.ofHours(30), Clock.fixed(NOW, ZoneId.of("Europe/Stockholm")));
	}

	@Test
	void upWhenEveryPersonWasCheckedInTime() {
		when(registryPersonRepositoryMock.countByCheckedBeforeOrCheckedIsNullAndCreatedBefore(any(), any())).thenReturn(0L);

		final var health = healthIndicator().health();

		assertThat(health.getStatus()).isEqualTo(UP);
		assertThat(health.getDetails()).isEmpty();
		verify(registryPersonRepositoryMock).countByCheckedBeforeOrCheckedIsNullAndCreatedBefore(checkedBefore.capture(), createdBefore.capture());
		assertThat(checkedBefore.getValue()).isAtSameInstantAs(LIMIT);
		assertThat(createdBefore.getValue()).isAtSameInstantAs(LIMIT);
	}

	@Test
	void downWithTheNumberOfPersonsNotCheckedInTime() {
		when(registryPersonRepositoryMock.countByCheckedBeforeOrCheckedIsNullAndCreatedBefore(any(), any())).thenReturn(3L);

		final var health = healthIndicator().health();

		assertThat(health.getStatus()).isEqualTo(DOWN);
		assertThat(health.getDetails()).isEqualTo(Map.of("personsNotCheckedInTime", 3L));
	}

	@Test
	void downWhenThePersonsCannotBeCounted() {
		when(registryPersonRepositoryMock.countByCheckedBeforeOrCheckedIsNullAndCreatedBefore(any(), any())).thenThrow(new DataAccessResourceFailureException("no connection"));

		assertThat(healthIndicator().health().getStatus()).isEqualTo(DOWN);
	}
}
