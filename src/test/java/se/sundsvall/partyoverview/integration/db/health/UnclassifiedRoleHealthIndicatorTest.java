package se.sundsvall.partyoverview.integration.db.health;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.health.contributor.Status;
import org.springframework.dao.DataAccessResourceFailureException;
import se.sundsvall.partyoverview.integration.db.PartyRoleRepository;
import se.sundsvall.partyoverview.integration.db.PartyRoleRepository.SourceRoleCount;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.boot.health.contributor.Status.DOWN;
import static org.springframework.boot.health.contributor.Status.UP;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.UNCLASSIFIED;

@ExtendWith(MockitoExtension.class)
class UnclassifiedRoleHealthIndicatorTest {

	@Mock
	private PartyRoleRepository partyRoleRepositoryMock;

	@InjectMocks
	private UnclassifiedRoleHealthIndicator healthIndicator;

	@Test
	void upWithoutUnclassifiedRoles() {
		when(partyRoleRepositoryMock.countPerMunicipalityAndSource(UNCLASSIFIED)).thenReturn(List.of());

		final var health = healthIndicator.health();

		assertThat(health.getStatus()).isEqualTo(UP);
		assertThat(health.getDetails()).isEmpty();
	}

	@Test
	void restrictedWithUnclassifiedRoles() {
		when(partyRoleRepositoryMock.countPerMunicipalityAndSource(UNCLASSIFIED)).thenReturn(List.of(
			new Count("2260", "CASE_DATA", 2),
			new Count("2281", "CASE_DATA", 1),
			new Count("2281", "SUPPORT_MANAGEMENT", 3)));

		final var health = healthIndicator.health();

		assertThat(health.getStatus()).isEqualTo(new Status("RESTRICTED"));
		assertThat(health.getDetails()).isEqualTo(Map.of(
			"2260", Map.of("CASE_DATA", 2L),
			"2281", Map.of("CASE_DATA", 1L, "SUPPORT_MANAGEMENT", 3L)));
	}

	@Test
	void downWhenTheRolesCannotBeRead() {
		when(partyRoleRepositoryMock.countPerMunicipalityAndSource(UNCLASSIFIED)).thenThrow(new DataAccessResourceFailureException("no connection"));

		assertThat(healthIndicator.health().getStatus()).isEqualTo(DOWN);
	}

	private record Count(String municipalityId, String source, long roleCount)
		implements
		SourceRoleCount {

		@Override
		public String getMunicipalityId() {
			return municipalityId;
		}

		@Override
		public String getSource() {
			return source;
		}

		@Override
		public long getRoleCount() {
			return roleCount;
		}
	}
}
