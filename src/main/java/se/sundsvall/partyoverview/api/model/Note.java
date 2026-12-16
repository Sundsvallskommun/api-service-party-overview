package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import se.sundsvall.dept44.common.validators.annotation.ValidNamespace;

import static io.swagger.v3.oas.annotations.media.Schema.AccessMode.READ_ONLY;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

@Schema(description = "A note on a customer")
public class Note {

	@Schema(description = "The note's id", examples = "3c1d6a0e-5b8f-4f0a-9d2e-6f7a8b9c0d1e", accessMode = READ_ONLY)
	private String id;

	@Schema(description = "The namespace of the note. Missing for a global note. Cannot be changed", examples = "CONTACTCENTER")
	@ValidNamespace(nullable = true)
	private String namespace;

	@Schema(description = "The subject", examples = "Samtal om bygglov", maxLength = 255)
	@Size(max = 255)
	private String subject;

	@Schema(description = "The text", examples = "Kunden ringde och frågade om sin ansökan.", maxLength = 10_000, requiredMode = REQUIRED)
	@NotBlank
	@Size(max = 10_000)
	private String body;

	@ArraySchema(arraySchema = @Schema(description = """
		The participants, sorted by type and then value. A participant that occurs more than once is saved once"""), maxItems = 50)
	@Size(max = 50)
	private List<@NotNull @Valid Participant> participants;

	@Schema(description = "The note's version, which is also its ETag", examples = "3", accessMode = READ_ONLY)
	private Long version;

	@Schema(description = "When the note was created", examples = "2026-11-02T10:15:30+01:00", accessMode = READ_ONLY)
	private OffsetDateTime created;

	@Schema(description = "Who created the note, the value in X-Sent-By", examples = "joe01doe", accessMode = READ_ONLY)
	private String createdBy;

	@Schema(description = "When the note was last changed", examples = "2026-11-03T08:00:00+01:00", accessMode = READ_ONLY)
	private OffsetDateTime modified;

	@Schema(description = "Who last changed the note, the value in X-Sent-By", examples = "joe01doe", accessMode = READ_ONLY)
	private String modifiedBy;

	public static Note create() {
		return new Note();
	}

	public String getId() {
		return id;
	}

	public void setId(final String id) {
		this.id = id;
	}

	public Note withId(final String id) {
		this.id = id;
		return this;
	}

	public String getNamespace() {
		return namespace;
	}

	public void setNamespace(final String namespace) {
		this.namespace = namespace;
	}

	public Note withNamespace(final String namespace) {
		this.namespace = namespace;
		return this;
	}

	public String getSubject() {
		return subject;
	}

	public void setSubject(final String subject) {
		this.subject = subject;
	}

	public Note withSubject(final String subject) {
		this.subject = subject;
		return this;
	}

	public String getBody() {
		return body;
	}

	public void setBody(final String body) {
		this.body = body;
	}

	public Note withBody(final String body) {
		this.body = body;
		return this;
	}

	public List<Participant> getParticipants() {
		return participants;
	}

	public void setParticipants(final List<Participant> participants) {
		this.participants = participants;
	}

	public Note withParticipants(final List<Participant> participants) {
		this.participants = participants;
		return this;
	}

	public Long getVersion() {
		return version;
	}

	public void setVersion(final Long version) {
		this.version = version;
	}

	public Note withVersion(final Long version) {
		this.version = version;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public Note withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public String getCreatedBy() {
		return createdBy;
	}

	public void setCreatedBy(final String createdBy) {
		this.createdBy = createdBy;
	}

	public Note withCreatedBy(final String createdBy) {
		this.createdBy = createdBy;
		return this;
	}

	public OffsetDateTime getModified() {
		return modified;
	}

	public void setModified(final OffsetDateTime modified) {
		this.modified = modified;
	}

	public Note withModified(final OffsetDateTime modified) {
		this.modified = modified;
		return this;
	}

	public String getModifiedBy() {
		return modifiedBy;
	}

	public void setModifiedBy(final String modifiedBy) {
		this.modifiedBy = modifiedBy;
	}

	public Note withModifiedBy(final String modifiedBy) {
		this.modifiedBy = modifiedBy;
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
		final var that = (Note) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(namespace, that.namespace)
			&& Objects.equals(subject, that.subject)
			&& Objects.equals(body, that.body)
			&& Objects.equals(participants, that.participants)
			&& Objects.equals(version, that.version)
			&& Objects.equals(created, that.created)
			&& Objects.equals(createdBy, that.createdBy)
			&& Objects.equals(modified, that.modified)
			&& Objects.equals(modifiedBy, that.modifiedBy);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, namespace, subject, body, participants, version, created, createdBy, modified, modifiedBy);
	}

	// The subject, body, participants and callers are left out, since they are never logged
	@Override
	public String toString() {
		return "Note{"
			+ "id='" + id + '\''
			+ ", namespace='" + namespace + '\''
			+ ", version=" + version
			+ ", created=" + created
			+ ", modified=" + modified
			+ '}';
	}
}
