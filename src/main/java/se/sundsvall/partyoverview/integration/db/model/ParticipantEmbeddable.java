package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Enumerated;
import java.util.Objects;

import static jakarta.persistence.EnumType.STRING;

/**
 * A participant in a note, given with type and value like the caller in {@code X-Sent-By}.
 * {@code value} is compared binary.
 */
@Embeddable
public class ParticipantEmbeddable {

	@Enumerated(STRING)
	@Column(name = "type", columnDefinition = "varchar(16)", nullable = false)
	private ParticipantType type;

	@Column(name = "value", columnDefinition = "varchar(255) collate utf8mb4_bin", nullable = false)
	private String value;

	public static ParticipantEmbeddable create() {
		return new ParticipantEmbeddable();
	}

	public ParticipantType getType() {
		return type;
	}

	public void setType(final ParticipantType type) {
		this.type = type;
	}

	public ParticipantEmbeddable withType(final ParticipantType type) {
		this.type = type;
		return this;
	}

	public String getValue() {
		return value;
	}

	public void setValue(final String value) {
		this.value = value;
	}

	public ParticipantEmbeddable withValue(final String value) {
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
		final var that = (ParticipantEmbeddable) o;
		return Objects.equals(type, that.type)
			&& Objects.equals(value, that.value);
	}

	@Override
	public int hashCode() {
		return Objects.hash(type, value);
	}

	@Override
	public String toString() {
		return "ParticipantEmbeddable{"
			+ "type=" + type
			+ ", value='" + value + '\''
			+ '}';
	}
}
