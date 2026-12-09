package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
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
 * One of a workplace's SNI codes, in the order LegalEntity gives them. The code points at
 * {@link SniClassificationEntity} without a foreign key.
 */
@Entity
@Table(name = "enterprise_workplace_sni_code",
	uniqueConstraints = @UniqueConstraint(name = "uq_enterprise_workplace_sni_code_workplace_id_ordinal", columnNames = {
		"workplace_id", "ordinal"
	}))
public class EnterpriseWorkplaceSniCodeEntity {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	private String id;

	@ManyToOne(fetch = LAZY, optional = false)
	@JoinColumn(name = "workplace_id", nullable = false, foreignKey = @ForeignKey(name = "fk_enterprise_workplace_sni_code_workplace_id"))
	@OnDelete(action = CASCADE)
	private EnterpriseWorkplaceEntity workplace;

	@Column(name = "ordinal", nullable = false)
	private int ordinal;

	@Column(name = "sni_code", length = 16, nullable = false)
	private String sniCode;

	@Column(name = "name", length = 255)
	private String name;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	public static EnterpriseWorkplaceSniCodeEntity create() {
		return new EnterpriseWorkplaceSniCodeEntity();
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

	public EnterpriseWorkplaceSniCodeEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public EnterpriseWorkplaceEntity getWorkplace() {
		return workplace;
	}

	public void setWorkplace(final EnterpriseWorkplaceEntity workplace) {
		this.workplace = workplace;
	}

	public EnterpriseWorkplaceSniCodeEntity withWorkplace(final EnterpriseWorkplaceEntity workplace) {
		this.workplace = workplace;
		return this;
	}

	public int getOrdinal() {
		return ordinal;
	}

	public void setOrdinal(final int ordinal) {
		this.ordinal = ordinal;
	}

	public EnterpriseWorkplaceSniCodeEntity withOrdinal(final int ordinal) {
		this.ordinal = ordinal;
		return this;
	}

	public String getSniCode() {
		return sniCode;
	}

	public void setSniCode(final String sniCode) {
		this.sniCode = sniCode;
	}

	public EnterpriseWorkplaceSniCodeEntity withSniCode(final String sniCode) {
		this.sniCode = sniCode;
		return this;
	}

	public String getName() {
		return name;
	}

	public void setName(final String name) {
		this.name = name;
	}

	public EnterpriseWorkplaceSniCodeEntity withName(final String name) {
		this.name = name;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public EnterpriseWorkplaceSniCodeEntity withCreated(final OffsetDateTime created) {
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
		final var that = (EnterpriseWorkplaceSniCodeEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(idOf(workplace), idOf(that.workplace))
			&& ordinal == that.ordinal
			&& Objects.equals(sniCode, that.sniCode)
			&& Objects.equals(name, that.name)
			&& Objects.equals(created, that.created);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, idOf(workplace), ordinal, sniCode, name, created);
	}

	@Override
	public String toString() {
		return "EnterpriseWorkplaceSniCodeEntity{"
			+ "id='" + id + '\''
			+ ", workplace='" + idOf(workplace) + '\''
			+ ", ordinal=" + ordinal
			+ ", sniCode='" + sniCode + '\''
			+ ", name='" + name + '\''
			+ ", created=" + created
			+ '}';
	}

	private static String idOf(final EnterpriseWorkplaceEntity entity) {
		return entity == null ? null : entity.getId();
	}
}
