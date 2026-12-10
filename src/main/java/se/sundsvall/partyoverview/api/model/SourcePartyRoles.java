package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Objects;

@Schema(description = "The party roles of a source")
public class SourcePartyRoles {

	@Schema(description = "The source", examples = "SUPPORT_MANAGEMENT")
	private String source;

	@ArraySchema(arraySchema = @Schema(description = "All roles of the source, in the form that they are replaced with. Sorted by namespace, with the roles without namespace first, and then by role"))
	private List<PartyRole> roles;

	public static SourcePartyRoles create() {
		return new SourcePartyRoles();
	}

	public String getSource() {
		return source;
	}

	public void setSource(final String source) {
		this.source = source;
	}

	public SourcePartyRoles withSource(final String source) {
		this.source = source;
		return this;
	}

	public List<PartyRole> getRoles() {
		return roles;
	}

	public void setRoles(final List<PartyRole> roles) {
		this.roles = roles;
	}

	public SourcePartyRoles withRoles(final List<PartyRole> roles) {
		this.roles = roles;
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
		final var that = (SourcePartyRoles) o;
		return Objects.equals(source, that.source)
			&& Objects.equals(roles, that.roles);
	}

	@Override
	public int hashCode() {
		return Objects.hash(source, roles);
	}

	@Override
	public String toString() {
		return "SourcePartyRoles{"
			+ "source='" + source + '\''
			+ ", roles=" + roles
			+ '}';
	}
}
