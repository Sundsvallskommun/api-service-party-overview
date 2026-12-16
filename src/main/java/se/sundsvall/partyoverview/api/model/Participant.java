package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.util.Objects;
import se.sundsvall.dept44.common.validators.annotation.OneOf;
import se.sundsvall.partyoverview.api.validation.ValidParticipant;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

@Schema(description = "A participant in a note, given by a type and a value like the caller in X-Sent-By. No name is stored")
@ValidParticipant
public class Participant {

	@Schema(description = "The type of identifier, with exactly this case", examples = "adAccount", allowableValues = {
		"adAccount", "partyId", "custom"
	}, requiredMode = REQUIRED)
	@NotNull
	@OneOf(value = {
		"adAccount", "partyId", "custom"
	}, nullable = true)
	private String type;

	@Schema(description = "The identifier. It is trimmed, and must then have 1-255 characters. A partyId must be a UUID, and is returned in lower case",
		examples = "joe01doe",
		requiredMode = REQUIRED)
	@NotNull
	private String value;

	public static Participant create() {
		return new Participant();
	}

	public String getType() {
		return type;
	}

	public void setType(final String type) {
		this.type = type;
	}

	public Participant withType(final String type) {
		this.type = type;
		return this;
	}

	public String getValue() {
		return value;
	}

	public void setValue(final String value) {
		this.value = value;
	}

	public Participant withValue(final String value) {
		this.value = value;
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
		final var that = (Participant) o;
		return Objects.equals(type, that.type)
			&& Objects.equals(value, that.value);
	}

	@Override
	public int hashCode() {
		return Objects.hash(type, value);
	}

	// The value is left out, since a note's participants are never logged
	@Override
	public String toString() {
		return "Participant{"
			+ "type='" + type + '\''
			+ '}';
	}
}
