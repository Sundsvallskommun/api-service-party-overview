package se.sundsvall.partyoverview.api.model;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;

import static se.sundsvall.partyoverview.api.model.ProtectionDescriptions.CUSTOMER_PROTECTION_LEVEL;

@Schema(description = "An object in a source, an errand, an asset or a contract, seen from the customer")
public class Engagement {

	@Schema(description = "The engagement's id", examples = "0d64beb2-3aa9-4a7c-8d5f-a5e1d1b3a6f1")
	private String id;

	@Schema(description = "The namespace of the engagement. Missing for a global engagement", examples = "CONTACTCENTER")
	private String namespace;

	@Schema(description = "The type of object", examples = "ERRAND", allowableValues = {
		"ERRAND", "ASSET", "CONTRACT"
	})
	private String objectType;

	@Schema(description = "The source of the object", examples = "SUPPORT_MANAGEMENT")
	private String source;

	@Schema(description = "The object's id in the source", examples = "f0882f1d-06bc-47fd-b017-1d8307f5ce95")
	private String objectId;

	@Schema(description = "The object's reference in the source", examples = "KC-23020004")
	private String reference;

	@Schema(description = "The object's category", examples = "Bygglov")
	private String category;

	@Schema(description = "The object's title", examples = "Ansökan om bygglov")
	private String title;

	@Schema(description = "The object's status in the source", examples = "ONGOING")
	private String status;

	@ArraySchema(arraySchema = @Schema(description = "The customer's roles in the object, sorted"))
	private List<String> roles;

	@Schema(description = "The first day the object is valid", examples = "2026-01-01")
	private LocalDate validFrom;

	@Schema(description = "The last day the object is valid", examples = "2026-12-31")
	private LocalDate validTo;

	@Schema(description = "When the object was created in the source", examples = "2026-11-02T10:15:30+01:00")
	private OffsetDateTime sourceCreated;

	@Schema(description = "When the object was last changed in the source", examples = "2026-11-03T08:00:00+01:00")
	private OffsetDateTime sourceModified;

	@Schema(description = CUSTOMER_PROTECTION_LEVEL, examples = "NONE", allowableValues = {
		"NONE", "UNVERIFIED", "UNKNOWN", "SECRECY_MARKING", "PROTECTED_REGISTRATION"
	})
	private String protectionLevel;

	@ArraySchema(arraySchema = @Schema(description = """
		The customer's contact details in the object. A channel with the same type and value is shown once, as on the \
		customer. They are shown neither on the customer nor on its other engagements"""))
	private List<ContactChannel> contactChannels;

	@ArraySchema(arraySchema = @Schema(description = """
		The contact persons in the object, each with its own protection level. They are shown neither on the customer nor on \
		its other engagements"""))
	private List<ContactPerson> contactPersons;

	public static Engagement create() {
		return new Engagement();
	}

	public String getId() {
		return id;
	}

	public void setId(final String id) {
		this.id = id;
	}

	public Engagement withId(final String id) {
		this.id = id;
		return this;
	}

	public String getNamespace() {
		return namespace;
	}

	public void setNamespace(final String namespace) {
		this.namespace = namespace;
	}

	public Engagement withNamespace(final String namespace) {
		this.namespace = namespace;
		return this;
	}

	public String getObjectType() {
		return objectType;
	}

	public void setObjectType(final String objectType) {
		this.objectType = objectType;
	}

	public Engagement withObjectType(final String objectType) {
		this.objectType = objectType;
		return this;
	}

	public String getSource() {
		return source;
	}

	public void setSource(final String source) {
		this.source = source;
	}

	public Engagement withSource(final String source) {
		this.source = source;
		return this;
	}

	public String getObjectId() {
		return objectId;
	}

	public void setObjectId(final String objectId) {
		this.objectId = objectId;
	}

	public Engagement withObjectId(final String objectId) {
		this.objectId = objectId;
		return this;
	}

	public String getReference() {
		return reference;
	}

	public void setReference(final String reference) {
		this.reference = reference;
	}

	public Engagement withReference(final String reference) {
		this.reference = reference;
		return this;
	}

	public String getCategory() {
		return category;
	}

	public void setCategory(final String category) {
		this.category = category;
	}

	public Engagement withCategory(final String category) {
		this.category = category;
		return this;
	}

	public String getTitle() {
		return title;
	}

	public void setTitle(final String title) {
		this.title = title;
	}

	public Engagement withTitle(final String title) {
		this.title = title;
		return this;
	}

	public String getStatus() {
		return status;
	}

	public void setStatus(final String status) {
		this.status = status;
	}

	public Engagement withStatus(final String status) {
		this.status = status;
		return this;
	}

	public List<String> getRoles() {
		return roles;
	}

	public void setRoles(final List<String> roles) {
		this.roles = roles;
	}

	public Engagement withRoles(final List<String> roles) {
		this.roles = roles;
		return this;
	}

	public LocalDate getValidFrom() {
		return validFrom;
	}

	public void setValidFrom(final LocalDate validFrom) {
		this.validFrom = validFrom;
	}

	public Engagement withValidFrom(final LocalDate validFrom) {
		this.validFrom = validFrom;
		return this;
	}

	public LocalDate getValidTo() {
		return validTo;
	}

	public void setValidTo(final LocalDate validTo) {
		this.validTo = validTo;
	}

	public Engagement withValidTo(final LocalDate validTo) {
		this.validTo = validTo;
		return this;
	}

	public OffsetDateTime getSourceCreated() {
		return sourceCreated;
	}

	public void setSourceCreated(final OffsetDateTime sourceCreated) {
		this.sourceCreated = sourceCreated;
	}

	public Engagement withSourceCreated(final OffsetDateTime sourceCreated) {
		this.sourceCreated = sourceCreated;
		return this;
	}

	public OffsetDateTime getSourceModified() {
		return sourceModified;
	}

	public void setSourceModified(final OffsetDateTime sourceModified) {
		this.sourceModified = sourceModified;
	}

	public Engagement withSourceModified(final OffsetDateTime sourceModified) {
		this.sourceModified = sourceModified;
		return this;
	}

	public String getProtectionLevel() {
		return protectionLevel;
	}

	public void setProtectionLevel(final String protectionLevel) {
		this.protectionLevel = protectionLevel;
	}

	public Engagement withProtectionLevel(final String protectionLevel) {
		this.protectionLevel = protectionLevel;
		return this;
	}

	public List<ContactChannel> getContactChannels() {
		return contactChannels;
	}

	public void setContactChannels(final List<ContactChannel> contactChannels) {
		this.contactChannels = contactChannels;
	}

	public Engagement withContactChannels(final List<ContactChannel> contactChannels) {
		this.contactChannels = contactChannels;
		return this;
	}

	public List<ContactPerson> getContactPersons() {
		return contactPersons;
	}

	public void setContactPersons(final List<ContactPerson> contactPersons) {
		this.contactPersons = contactPersons;
	}

	public Engagement withContactPersons(final List<ContactPerson> contactPersons) {
		this.contactPersons = contactPersons;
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
		final var that = (Engagement) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(namespace, that.namespace)
			&& Objects.equals(objectType, that.objectType)
			&& Objects.equals(source, that.source)
			&& Objects.equals(objectId, that.objectId)
			&& Objects.equals(reference, that.reference)
			&& Objects.equals(category, that.category)
			&& Objects.equals(title, that.title)
			&& Objects.equals(status, that.status)
			&& Objects.equals(roles, that.roles)
			&& Objects.equals(validFrom, that.validFrom)
			&& Objects.equals(validTo, that.validTo)
			&& Objects.equals(sourceCreated, that.sourceCreated)
			&& Objects.equals(sourceModified, that.sourceModified)
			&& Objects.equals(protectionLevel, that.protectionLevel)
			&& Objects.equals(contactChannels, that.contactChannels)
			&& Objects.equals(contactPersons, that.contactPersons);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, namespace, objectType, source, objectId, reference, category, title, status, roles, validFrom, validTo, sourceCreated, sourceModified, protectionLevel,
			contactChannels, contactPersons);
	}

	@Override
	public String toString() {
		return "Engagement{"
			+ "id='" + id + '\''
			+ ", namespace='" + namespace + '\''
			+ ", objectType='" + objectType + '\''
			+ ", source='" + source + '\''
			+ ", objectId='" + objectId + '\''
			+ ", reference='" + reference + '\''
			+ ", category='" + category + '\''
			+ ", title='" + title + '\''
			+ ", status='" + status + '\''
			+ ", roles=" + roles
			+ ", validFrom=" + validFrom
			+ ", validTo=" + validTo
			+ ", sourceCreated=" + sourceCreated
			+ ", sourceModified=" + sourceModified
			+ ", protectionLevel='" + protectionLevel + '\''
			+ ", contactChannels=" + contactChannels
			+ ", contactPersons=" + contactPersons
			+ '}';
	}
}
