package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.Objects;
import se.sundsvall.dept44.common.validators.annotation.OneOf;
import se.sundsvall.partyoverview.api.validation.ValidLegalId;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

@Schema(description = "The number to look a customer up with. It is mapped to a partyId and then thrown away, and it is never stored or logged")
@ValidLegalId
public class CustomerLookup {

	@Schema(description = """
		A personal identity number with 12 digits for PRIVATE. For ENTERPRISE an organization number with 10 digits, or for a \
		sole trader the owner's personal identity number with 10 or 12 digits. Written without a hyphen""",
		examples = "5563793586",
		requiredMode = REQUIRED)
	@NotBlank
	private String legalId;

	@Schema(description = "The kind of party that the number belongs to", examples = "ENTERPRISE", allowableValues = {
		"PRIVATE", "ENTERPRISE"
	}, requiredMode = REQUIRED)
	@NotNull
	@OneOf(value = {
		"PRIVATE", "ENTERPRISE"
	}, nullable = true)
	private String partyType;

	public static CustomerLookup create() {
		return new CustomerLookup();
	}

	public String getLegalId() {
		return legalId;
	}

	public void setLegalId(final String legalId) {
		this.legalId = legalId;
	}

	public CustomerLookup withLegalId(final String legalId) {
		this.legalId = legalId;
		return this;
	}

	public String getPartyType() {
		return partyType;
	}

	public void setPartyType(final String partyType) {
		this.partyType = partyType;
	}

	public CustomerLookup withPartyType(final String partyType) {
		this.partyType = partyType;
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
		final var that = (CustomerLookup) o;
		return Objects.equals(legalId, that.legalId)
			&& Objects.equals(partyType, that.partyType);
	}

	@Override
	public int hashCode() {
		return Objects.hash(legalId, partyType);
	}

	/**
	 * Leaves the number out, so that it is never logged.
	 */
	@Override
	public String toString() {
		return "CustomerLookup{"
			+ "partyType='" + partyType + '\''
			+ '}';
	}
}
