package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Enumerated;
import java.util.Objects;

import static jakarta.persistence.EnumType.STRING;

/**
 * A channel, an e-mail address or a phone number, in {@code contact_channel} and
 * {@code contact_setting_channel}. {@code value} is compared binary, so two values that differ only in case are two
 * channels.
 */
@Embeddable
public class ChannelEmbeddable {

	@Enumerated(STRING)
	@Column(name = "type", columnDefinition = "varchar(32)", nullable = false)
	private ChannelType type;

	@Column(name = "value", columnDefinition = "varchar(255) collate utf8mb4_bin", nullable = false)
	private String value;

	public static ChannelEmbeddable create() {
		return new ChannelEmbeddable();
	}

	public ChannelType getType() {
		return type;
	}

	public void setType(final ChannelType type) {
		this.type = type;
	}

	public ChannelEmbeddable withType(final ChannelType type) {
		this.type = type;
		return this;
	}

	public String getValue() {
		return value;
	}

	public void setValue(final String value) {
		this.value = value;
	}

	public ChannelEmbeddable withValue(final String value) {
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
		final var that = (ChannelEmbeddable) o;
		return Objects.equals(type, that.type)
			&& Objects.equals(value, that.value);
	}

	@Override
	public int hashCode() {
		return Objects.hash(type, value);
	}

	@Override
	public String toString() {
		return "ChannelEmbeddable{"
			+ "type=" + type
			+ ", value='" + value + '\''
			+ '}';
	}
}
