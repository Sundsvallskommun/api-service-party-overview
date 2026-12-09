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
 * A workplace's postal address or visiting address.
 */
@Entity
@Table(name = "enterprise_workplace_address",
	indexes = @Index(name = "idx_enterprise_workplace_address_workplace_id", columnList = "workplace_id"))
public class EnterpriseWorkplaceAddressEntity {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	private String id;

	@ManyToOne(fetch = LAZY, optional = false)
	@JoinColumn(name = "workplace_id", nullable = false, foreignKey = @ForeignKey(name = "fk_enterprise_workplace_address_workplace_id"))
	@OnDelete(action = CASCADE)
	private EnterpriseWorkplaceEntity workplace;

	@Embedded
	@AttributeOverride(name = "addressType", column = @Column(name = "address_type", columnDefinition = "varchar(32)", nullable = false))
	private AddressEmbeddable address;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	public static EnterpriseWorkplaceAddressEntity create() {
		return new EnterpriseWorkplaceAddressEntity();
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

	public EnterpriseWorkplaceAddressEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public EnterpriseWorkplaceEntity getWorkplace() {
		return workplace;
	}

	public void setWorkplace(final EnterpriseWorkplaceEntity workplace) {
		this.workplace = workplace;
	}

	public EnterpriseWorkplaceAddressEntity withWorkplace(final EnterpriseWorkplaceEntity workplace) {
		this.workplace = workplace;
		return this;
	}

	public AddressEmbeddable getAddress() {
		return address;
	}

	public void setAddress(final AddressEmbeddable address) {
		this.address = address;
	}

	public EnterpriseWorkplaceAddressEntity withAddress(final AddressEmbeddable address) {
		this.address = address;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public EnterpriseWorkplaceAddressEntity withCreated(final OffsetDateTime created) {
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
		final var that = (EnterpriseWorkplaceAddressEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(idOf(workplace), idOf(that.workplace))
			&& Objects.equals(address, that.address)
			&& Objects.equals(created, that.created);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, idOf(workplace), address, created);
	}

	@Override
	public String toString() {
		return "EnterpriseWorkplaceAddressEntity{"
			+ "id='" + id + '\''
			+ ", workplace='" + idOf(workplace) + '\''
			+ ", address=" + address
			+ ", created=" + created
			+ '}';
	}

	private static String idOf(final EnterpriseWorkplaceEntity entity) {
		return entity == null ? null : entity.getId();
	}
}
