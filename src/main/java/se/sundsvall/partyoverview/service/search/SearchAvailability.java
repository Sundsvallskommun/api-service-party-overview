package se.sundsvall.partyoverview.service.search;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;

/**
 * Whether the search is turned on in this environment, with {@code spring.jpa.properties.hibernate.search.enabled}.
 * It is off by default. Hibernate Search does not start when it is off, so nothing may call it then.
 */
@Component
public class SearchAvailability {

	static final String SEARCH_DISABLED = "The search is not turned on in this environment";

	private final boolean enabled;

	public SearchAvailability(@Value("${spring.jpa.properties.hibernate.search.enabled:false}") final boolean enabled) {
		this.enabled = enabled;
	}

	/**
	 * @return true if the search is turned on
	 */
	public boolean isEnabled() {
		return enabled;
	}

	/**
	 * @throws ThrowableProblem 503 Service Unavailable if the search is turned off
	 */
	public void verifyEnabled() {
		if (!enabled) {
			throw Problem.valueOf(SERVICE_UNAVAILABLE, SEARCH_DISABLED);
		}
	}
}
