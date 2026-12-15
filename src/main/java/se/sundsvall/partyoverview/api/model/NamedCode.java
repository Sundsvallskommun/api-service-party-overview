package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Objects;

@Schema(description = "A code with its name, as LegalEntity gives it")
public class NamedCode {

	@Schema(description = "The code", examples = "8")
	private String code;

	@Schema(description = "The name of the code", examples = "200–499 anställda")
	private String name;

	public static NamedCode create() {
		return new NamedCode();
	}

	public String getCode() {
		return code;
	}

	public void setCode(final String code) {
		this.code = code;
	}

	public NamedCode withCode(final String code) {
		this.code = code;
		return this;
	}

	public String getName() {
		return name;
	}

	public void setName(final String name) {
		this.name = name;
	}

	public NamedCode withName(final String name) {
		this.name = name;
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
		final var that = (NamedCode) o;
		return Objects.equals(code, that.code)
			&& Objects.equals(name, that.name);
	}

	@Override
	public int hashCode() {
		return Objects.hash(code, name);
	}

	@Override
	public String toString() {
		return "NamedCode{"
			+ "code='" + code + '\''
			+ ", name='" + name + '\''
			+ '}';
	}
}
