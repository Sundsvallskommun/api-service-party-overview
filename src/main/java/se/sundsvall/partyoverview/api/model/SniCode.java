package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Objects;

@Schema(description = "An SNI code, the Swedish standard industrial classification")
public class SniCode {

	@Schema(description = "The code, without dots and spaces", examples = "70100")
	private String code;

	@Schema(description = "The name of the code", examples = "Verksamheter som utövas av huvudkontor")
	private String name;

	public static SniCode create() {
		return new SniCode();
	}

	public String getCode() {
		return code;
	}

	public void setCode(final String code) {
		this.code = code;
	}

	public SniCode withCode(final String code) {
		this.code = code;
		return this;
	}

	public String getName() {
		return name;
	}

	public void setName(final String name) {
		this.name = name;
	}

	public SniCode withName(final String name) {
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
		final var that = (SniCode) o;
		return Objects.equals(code, that.code)
			&& Objects.equals(name, that.name);
	}

	@Override
	public int hashCode() {
		return Objects.hash(code, name);
	}

	@Override
	public String toString() {
		return "SniCode{"
			+ "code='" + code + '\''
			+ ", name='" + name + '\''
			+ '}';
	}
}
