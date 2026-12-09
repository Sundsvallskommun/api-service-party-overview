package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

/**
 * The primary key of {@code customer_label}: the customer and the label.
 */
@Embeddable
public class CustomerLabelId implements Serializable {

	private static final long serialVersionUID = 1L;

	@Column(name = "customer_id", length = 36)
	private String customerId;

	@Column(name = "label_id", length = 36)
	private String labelId;

	public static CustomerLabelId create() {
		return new CustomerLabelId();
	}

	public String getCustomerId() {
		return customerId;
	}

	public void setCustomerId(final String customerId) {
		this.customerId = customerId;
	}

	public CustomerLabelId withCustomerId(final String customerId) {
		this.customerId = customerId;
		return this;
	}

	public String getLabelId() {
		return labelId;
	}

	public void setLabelId(final String labelId) {
		this.labelId = labelId;
	}

	public CustomerLabelId withLabelId(final String labelId) {
		this.labelId = labelId;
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
		final var that = (CustomerLabelId) o;
		return Objects.equals(customerId, that.customerId)
			&& Objects.equals(labelId, that.labelId);
	}

	@Override
	public int hashCode() {
		return Objects.hash(customerId, labelId);
	}

	@Override
	public String toString() {
		return "CustomerLabelId{"
			+ "customerId='" + customerId + '\''
			+ ", labelId='" + labelId + '\''
			+ '}';
	}
}
