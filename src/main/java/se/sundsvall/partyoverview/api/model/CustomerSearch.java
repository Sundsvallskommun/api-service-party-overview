package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Objects;
import se.sundsvall.dept44.common.validators.annotation.OneOf;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

@Schema(description = "A free-text search among the municipality's customers. The query is in the body to keep it out of the URL, and it is never logged")
public class CustomerSearch {

	@Schema(description = """
		The words to search for, at most 255 characters and 10 words, where a word is a sequence of letters and digits. Every word \
		must be found in some field of the customer: the name, the addresses, the contact details and contact persons, the \
		engagements' titles and categories, the notes, and a company's business and workplaces. The whole query is also \
		looked for as an engagement's reference, and when it has only digits, spaces, +, -, ( and ), as a phone number \
		in any format. | for either of two words, "a phrase", parentheses and \\ before a special character can be used, while -, * and ~ count as \
		separators, so that -x searches for x and * alone finds nothing""",
		examples = "Anna Sundsvall",
		requiredMode = REQUIRED)
	@NotBlank
	@Size(max = 255)
	private String query;

	@Schema(description = "Only customers of this kind. Without it, both kinds", examples = "PRIVATE", allowableValues = {
		"PRIVATE", "ENTERPRISE"
	})
	@OneOf(value = {
		"PRIVATE", "ENTERPRISE"
	}, nullable = true)
	private String partyType;

	public static CustomerSearch create() {
		return new CustomerSearch();
	}

	public String getQuery() {
		return query;
	}

	public void setQuery(final String query) {
		this.query = query;
	}

	public CustomerSearch withQuery(final String query) {
		this.query = query;
		return this;
	}

	public String getPartyType() {
		return partyType;
	}

	public void setPartyType(final String partyType) {
		this.partyType = partyType;
	}

	public CustomerSearch withPartyType(final String partyType) {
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
		final var that = (CustomerSearch) o;
		return Objects.equals(query, that.query)
			&& Objects.equals(partyType, that.partyType);
	}

	@Override
	public int hashCode() {
		return Objects.hash(query, partyType);
	}

	/**
	 * Leaves the query out, so that it is never logged.
	 */
	@Override
	public String toString() {
		return "CustomerSearch{"
			+ "partyType='" + partyType + '\''
			+ '}';
	}
}
