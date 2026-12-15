package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Objects;

@Schema(description = "Who performed an activity, as the source gave it")
public class PerformedBy {

	@Schema(description = "The type of identifier", examples = "AD_ACCOUNT")
	private String type;

	@Schema(description = "The identifier", examples = "joe01doe")
	private String value;

	public static PerformedBy create() {
		return new PerformedBy();
	}

	public String getType() {
		return type;
	}

	public void setType(final String type) {
		this.type = type;
	}

	public PerformedBy withType(final String type) {
		this.type = type;
		return this;
	}

	public String getValue() {
		return value;
	}

	public void setValue(final String value) {
		this.value = value;
	}

	public PerformedBy withValue(final String value) {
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
		final var that = (PerformedBy) o;
		return Objects.equals(type, that.type)
			&& Objects.equals(value, that.value);
	}

	@Override
	public int hashCode() {
		return Objects.hash(type, value);
	}

	@Override
	public String toString() {
		return "PerformedBy{"
			+ "type='" + type + '\''
			+ ", value='" + value + '\''
			+ '}';
	}
}
