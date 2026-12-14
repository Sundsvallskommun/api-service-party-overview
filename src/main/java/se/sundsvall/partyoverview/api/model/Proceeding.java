package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.Objects;

@Schema(description = "An ongoing liquidation, bankruptcy or reconstruction of a company")
public class Proceeding {

	@Schema(description = "The code of the proceeding", examples = "KK")
	private String code;

	@Schema(description = "The name of the proceeding", examples = "Konkurs")
	private String name;

	@Schema(description = "When the proceeding started", examples = "2026-03-01")
	private LocalDate started;

	public static Proceeding create() {
		return new Proceeding();
	}

	public String getCode() {
		return code;
	}

	public void setCode(final String code) {
		this.code = code;
	}

	public Proceeding withCode(final String code) {
		this.code = code;
		return this;
	}

	public String getName() {
		return name;
	}

	public void setName(final String name) {
		this.name = name;
	}

	public Proceeding withName(final String name) {
		this.name = name;
		return this;
	}

	public LocalDate getStarted() {
		return started;
	}

	public void setStarted(final LocalDate started) {
		this.started = started;
	}

	public Proceeding withStarted(final LocalDate started) {
		this.started = started;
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
		final var that = (Proceeding) o;
		return Objects.equals(code, that.code)
			&& Objects.equals(name, that.name)
			&& Objects.equals(started, that.started);
	}

	@Override
	public int hashCode() {
		return Objects.hash(code, name, started);
	}

	@Override
	public String toString() {
		return "Proceeding{"
			+ "code='" + code + '\''
			+ ", name='" + name + '\''
			+ ", started=" + started
			+ '}';
	}
}
