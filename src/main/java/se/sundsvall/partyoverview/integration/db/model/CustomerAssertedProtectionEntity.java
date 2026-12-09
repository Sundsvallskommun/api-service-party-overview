package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.TimeZoneStorage;
import org.hibernate.annotations.UuidGenerator;

import static jakarta.persistence.EnumType.STRING;
import static jakarta.persistence.FetchType.LAZY;
import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.hibernate.annotations.OnDeleteAction.CASCADE;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/**
 * The protection that a source has stated for the customer in a {@code CUSTOMER} message, one row
 * per customer and source.
 */
@Entity
@Table(name = "customer_asserted_protection",
	uniqueConstraints = @UniqueConstraint(name = "uq_customer_asserted_protection_customer_id_source", columnNames = {
		"customer_id", "source"
	}))
public class CustomerAssertedProtectionEntity {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	private String id;

	@ManyToOne(fetch = LAZY, optional = false)
	@JoinColumn(name = "customer_id", nullable = false, foreignKey = @ForeignKey(name = "fk_customer_asserted_protection_customer_id"))
	@OnDelete(action = CASCADE)
	private CustomerEntity customer;

	@Column(name = "source", length = 64, nullable = false)
	private String source;

	@Enumerated(STRING)
	@Column(name = "protection", columnDefinition = "varchar(32)", nullable = false)
	private ProtectionLevel protection;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "modified")
	private OffsetDateTime modified;

	public static CustomerAssertedProtectionEntity create() {
		return new CustomerAssertedProtectionEntity();
	}

	@PrePersist
	void onCreate() {
		created = now(systemDefault()).truncatedTo(MILLIS);
	}

	@PreUpdate
	void onUpdate() {
		modified = now(systemDefault()).truncatedTo(MILLIS);
	}

	public String getId() {
		return id;
	}

	public void setId(final String id) {
		this.id = id;
	}

	public CustomerAssertedProtectionEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public CustomerEntity getCustomer() {
		return customer;
	}

	public void setCustomer(final CustomerEntity customer) {
		this.customer = customer;
	}

	public CustomerAssertedProtectionEntity withCustomer(final CustomerEntity customer) {
		this.customer = customer;
		return this;
	}

	public String getSource() {
		return source;
	}

	public void setSource(final String source) {
		this.source = source;
	}

	public CustomerAssertedProtectionEntity withSource(final String source) {
		this.source = source;
		return this;
	}

	public ProtectionLevel getProtection() {
		return protection;
	}

	public void setProtection(final ProtectionLevel protection) {
		this.protection = protection;
	}

	public CustomerAssertedProtectionEntity withProtection(final ProtectionLevel protection) {
		this.protection = protection;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public CustomerAssertedProtectionEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public OffsetDateTime getModified() {
		return modified;
	}

	public void setModified(final OffsetDateTime modified) {
		this.modified = modified;
	}

	public CustomerAssertedProtectionEntity withModified(final OffsetDateTime modified) {
		this.modified = modified;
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
		final var that = (CustomerAssertedProtectionEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(idOf(customer), idOf(that.customer))
			&& Objects.equals(source, that.source)
			&& Objects.equals(protection, that.protection)
			&& Objects.equals(created, that.created)
			&& Objects.equals(modified, that.modified);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, idOf(customer), source, protection, created, modified);
	}

	@Override
	public String toString() {
		return "CustomerAssertedProtectionEntity{"
			+ "id='" + id + '\''
			+ ", customer='" + idOf(customer) + '\''
			+ ", source='" + source + '\''
			+ ", protection=" + protection
			+ ", created=" + created
			+ ", modified=" + modified
			+ '}';
	}

	private static String idOf(final CustomerEntity entity) {
		return entity == null ? null : entity.getId();
	}
}
