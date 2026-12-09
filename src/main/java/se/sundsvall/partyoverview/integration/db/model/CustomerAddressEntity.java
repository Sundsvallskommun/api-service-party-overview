package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.TimeZoneStorage;
import org.hibernate.annotations.UuidGenerator;

import static jakarta.persistence.FetchType.LAZY;
import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.hibernate.annotations.OnDeleteAction.CASCADE;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/**
 * One of a customer's addresses. The rows are replaced as a whole and never updated.
 */
@Entity
@Table(name = "customer_address",
	indexes = @Index(name = "idx_customer_address_customer_id", columnList = "customer_id"))
public class CustomerAddressEntity {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	private String id;

	@ManyToOne(fetch = LAZY, optional = false)
	@JoinColumn(name = "customer_id", nullable = false, foreignKey = @ForeignKey(name = "fk_customer_address_customer_id"))
	@OnDelete(action = CASCADE)
	private CustomerEntity customer;

	@Embedded
	@AttributeOverride(name = "addressType", column = @Column(name = "address_type", columnDefinition = "varchar(32)", nullable = false))
	private AddressEmbeddable address;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	public static CustomerAddressEntity create() {
		return new CustomerAddressEntity();
	}

	@PrePersist
	void onCreate() {
		created = now(systemDefault()).truncatedTo(MILLIS);
	}

	public String getId() {
		return id;
	}

	public void setId(final String id) {
		this.id = id;
	}

	public CustomerAddressEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public CustomerEntity getCustomer() {
		return customer;
	}

	public void setCustomer(final CustomerEntity customer) {
		this.customer = customer;
	}

	public CustomerAddressEntity withCustomer(final CustomerEntity customer) {
		this.customer = customer;
		return this;
	}

	public AddressEmbeddable getAddress() {
		return address;
	}

	public void setAddress(final AddressEmbeddable address) {
		this.address = address;
	}

	public CustomerAddressEntity withAddress(final AddressEmbeddable address) {
		this.address = address;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public CustomerAddressEntity withCreated(final OffsetDateTime created) {
		this.created = created;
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
		final var that = (CustomerAddressEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(idOf(customer), idOf(that.customer))
			&& Objects.equals(address, that.address)
			&& Objects.equals(created, that.created);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, idOf(customer), address, created);
	}

	@Override
	public String toString() {
		return "CustomerAddressEntity{"
			+ "id='" + id + '\''
			+ ", customer='" + idOf(customer) + '\''
			+ ", address=" + address
			+ ", created=" + created
			+ '}';
	}

	private static String idOf(final CustomerEntity entity) {
		return entity == null ? null : entity.getId();
	}
}
