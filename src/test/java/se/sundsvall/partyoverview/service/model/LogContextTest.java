package se.sundsvall.partyoverview.service.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.partyoverview.integration.db.model.LogChannel.REST;

class LogContextTest {

	@Test
	void restHasTheRequestIdAndTheCaller() {
		assertThat(LogContext.rest("request-id", "joe01doe"))
			.isEqualTo(new LogContext(REST, null, "request-id", null, null, null, null, null, "joe01doe"));
	}

	@Test
	void withObjectIdKeepsTheRest() {
		assertThat(LogContext.rest("request-id", "joe01doe").withObjectId("note-id"))
			.isEqualTo(new LogContext(REST, null, "request-id", null, null, "note-id", null, null, "joe01doe"));
	}

	@Test
	void withoutObjectLeavesTheObjectAndTheCallerOut() {
		assertThat(LogContext.rest("request-id", "joe01doe").withObjectId("note-id").withoutObject())
			.isEqualTo(new LogContext(REST, null, "request-id", null, null, null, null, null, null));
	}

	@Test
	void forContactRemovedHasOnlyTheSourceOfTheRows() {
		assertThat(LogContext.rest("request-id", "joe01doe").withObjectId("note-id").forContactRemoved("CASE_DATA"))
			.isEqualTo(new LogContext(REST, null, "request-id", "CASE_DATA", null, null, null, null, null));
	}
}
