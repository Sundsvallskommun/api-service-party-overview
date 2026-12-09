package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.TimeZoneStorage;

import static jakarta.persistence.FetchType.LAZY;
import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.hibernate.annotations.OnDeleteAction.CASCADE;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/**
 * A label on a customer. Neither the customer nor the label has a collection, so the database's
 * cascades delete the row with either of them.
 */
@Entity
@Table(name = "customer_label",
	indexes = @Index(name = "idx_customer_label_label_id", columnList = "label_id"))
public class CustomerLabelEntity {

	@EmbeddedId
	private CustomerLabelId id = new CustomerLabelId();

	@MapsId("customerId")
	@ManyToOne(fetch = LAZY, optional = false)
	@JoinColumn(name = "customer_id", columnDefinition = "varchar(36)", foreignKey = @ForeignKey(name = "fk_customer_label_customer_id"))
	@OnDelete(action = CASCADE)
	private CustomerEntity customer;

	@MapsId("labelId")
	@ManyToOne(fetch = LAZY, optional = false)
	@JoinColumn(name = "label_id", columnDefinition = "varchar(36)", foreignKey = @ForeignKey(name = "fk_customer_label_label_id"))
	@OnDelete(action = CASCADE)
	private LabelEntity label;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	@Column(name = "created_by", length = 255, nullable = false)
	private String createdBy;

	public static CustomerLabelEntity create() {
		return new CustomerLabelEntity();
	}

	@PrePersist
	void onCreate() {
		created = now(systemDefault()).truncatedTo(MILLIS);
	}

	public CustomerLabelId getId() {
		return id;
	}

	public void setId(final CustomerLabelId id) {
		this.id = id;
	}

	public CustomerLabelEntity withId(final CustomerLabelId id) {
		this.id = id;
		return this;
	}

	public CustomerEntity getCustomer() {
		return customer;
	}

	public void setCustomer(final CustomerEntity customer) {
		this.customer = customer;
	}

	public CustomerLabelEntity withCustomer(final CustomerEntity customer) {
		this.customer = customer;
		return this;
	}

	public LabelEntity getLabel() {
		return label;
	}

	public void setLabel(final LabelEntity label) {
		this.label = label;
	}

	public CustomerLabelEntity withLabel(final LabelEntity label) {
		this.label = label;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public CustomerLabelEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public String getCreatedBy() {
		return createdBy;
	}

	public void setCreatedBy(final String createdBy) {
		this.createdBy = createdBy;
	}

	public CustomerLabelEntity withCreatedBy(final String createdBy) {
		this.createdBy = createdBy;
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
		final var that = (CustomerLabelEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(idOf(customer), idOf(that.customer))
			&& Objects.equals(idOf(label), idOf(that.label))
			&& Objects.equals(created, that.created)
			&& Objects.equals(createdBy, that.createdBy);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, idOf(customer), idOf(label), created, createdBy);
	}

	@Override
	public String toString() {
		return "CustomerLabelEntity{"
			+ "id=" + id
			+ ", customer='" + idOf(customer) + '\''
			+ ", label='" + idOf(label) + '\''
			+ ", created=" + created
			+ ", createdBy='" + createdBy + '\''
			+ '}';
	}

	private static String idOf(final CustomerEntity entity) {
		return entity == null ? null : entity.getId();
	}

	private static String idOf(final LabelEntity entity) {
		return entity == null ? null : entity.getId();
	}
}
