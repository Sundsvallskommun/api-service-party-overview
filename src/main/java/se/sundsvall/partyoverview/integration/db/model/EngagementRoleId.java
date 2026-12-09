package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

/**
 * The primary key of {@code engagement_role}: the engagement and one of the customer's roles in the
 * object.
 */
@Embeddable
public class EngagementRoleId implements Serializable {

	private static final long serialVersionUID = 1L;

	@Column(name = "engagement_id", length = 36)
	private String engagementId;

	@Column(name = "role", columnDefinition = "varchar(64) collate utf8mb4_bin", nullable = false)
	private String role;

	public static EngagementRoleId create() {
		return new EngagementRoleId();
	}

	public String getEngagementId() {
		return engagementId;
	}

	public void setEngagementId(final String engagementId) {
		this.engagementId = engagementId;
	}

	public EngagementRoleId withEngagementId(final String engagementId) {
		this.engagementId = engagementId;
		return this;
	}

	public String getRole() {
		return role;
	}

	public void setRole(final String role) {
		this.role = role;
	}

	public EngagementRoleId withRole(final String role) {
		this.role = role;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (o == null || getClass() != o.getClass()) {
			return false;
		}
		final var that = (EngagementRoleId) o;
		return Objects.equals(engagementId, that.engagementId)
			&& Objects.equals(role, that.role);
	}

	@Override
	public int hashCode() {
		return Objects.hash(engagementId, role);
	}

	@Override
	public String toString() {
		return "EngagementRoleId{"
			+ "engagementId='" + engagementId + '\''
			+ ", role='" + role + '\''
			+ '}';
	}
}
