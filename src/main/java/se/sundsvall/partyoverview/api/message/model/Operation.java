package se.sundsvall.partyoverview.api.message.model;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(
	description = "What the message does with the object. UPDATE carries the whole state of the object, also at the initial load. DELETE removes the object, both when it is gone in the source and when it should no longer be shown. Every deletion is published",
	enumAsRef = true)
public enum Operation {
	UPDATE,
	DELETE
}
