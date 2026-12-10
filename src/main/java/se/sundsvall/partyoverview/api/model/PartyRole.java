package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Objects;
import se.sundsvall.dept44.common.validators.annotation.OneOf;
import se.sundsvall.dept44.common.validators.annotation.ValidNamespace;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

@Schema(description = "The classification of a role code in a source. It decides whether a party with the role becomes a customer or a contact person")
public class PartyRole {

	@Schema(description = "The namespace that the classification applies to, regardless of case. Without it, the classification applies to all namespaces of the source", examples = "CONTACTCENTER")
	@ValidNamespace(nullable = true)
	private String namespace;

	@Schema(description = "The role code in the source, compared regardless of case. Leading and trailing whitespace is removed. The empty role \"\" classifies parties without roles", examples = "APPLICANT", requiredMode = REQUIRED)
	@NotNull
	@Size(max = 64)
	private String role;

	@Schema(
		description = "What a party with the role becomes. UNCLASSIFIED is a role that has occurred in a message without being classified. It only occurs in responses and is not accepted in a request",
		examples = "CUSTOMER",
		allowableValues = {
			"CUSTOMER", "CONTACT_PERSON", "IGNORED", "UNCLASSIFIED"
		},
		requiredMode = REQUIRED)
	@OneOf({
		"CUSTOMER", "CONTACT_PERSON", "IGNORED"
	})
	private String classification;

	public static PartyRole create() {
		return new PartyRole();
	}

	public String getNamespace() {
		return namespace;
	}

	public void setNamespace(final String namespace) {
		this.namespace = namespace;
	}

	public PartyRole withNamespace(final String namespace) {
		this.namespace = namespace;
		return this;
	}

	public String getRole() {
		return role;
	}

	public void setRole(final String role) {
		this.role = role;
	}

	public PartyRole withRole(final String role) {
		this.role = role;
		return this;
	}

	public String getClassification() {
		return classification;
	}

	public void setClassification(final String classification) {
		this.classification = classification;
	}

	public PartyRole withClassification(final String classification) {
		this.classification = classification;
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
		final var that = (PartyRole) o;
		return Objects.equals(namespace, that.namespace)
			&& Objects.equals(role, that.role)
			&& Objects.equals(classification, that.classification);
	}

	@Override
	public int hashCode() {
		return Objects.hash(namespace, role, classification);
	}

	@Override
	public String toString() {
		return "PartyRole{"
			+ "namespace='" + namespace + '\''
			+ ", role='" + role + '\''
			+ ", classification='" + classification + '\''
			+ '}';
	}
}
