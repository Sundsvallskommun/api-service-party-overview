package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDate;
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
 * An ongoing liquidation, bankruptcy or reconstruction of a company.
 */
@Entity
@Table(name = "enterprise_proceeding",
	indexes = @Index(name = "idx_enterprise_proceeding_customer_id", columnList = "customer_id"))
public class EnterpriseProceedingEntity {

	@Id
	@UuidGenerator
	@Column(name = "id", length = 36)
	private String id;

	@ManyToOne(fetch = LAZY, optional = false)
	@JoinColumn(name = "customer_id", nullable = false, foreignKey = @ForeignKey(name = "fk_enterprise_proceeding_customer_id"))
	@OnDelete(action = CASCADE)
	private EnterpriseProfileEntity profile;

	@Column(name = "code", length = 32)
	private String code;

	@Column(name = "name", length = 255)
	private String name;

	@Column(name = "started")
	private LocalDate started;

	@TimeZoneStorage(NORMALIZE)
	@Column(name = "created", nullable = false)
	private OffsetDateTime created;

	public static EnterpriseProceedingEntity create() {
		return new EnterpriseProceedingEntity();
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

	public EnterpriseProceedingEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public EnterpriseProfileEntity getProfile() {
		return profile;
	}

	public void setProfile(final EnterpriseProfileEntity profile) {
		this.profile = profile;
	}

	public EnterpriseProceedingEntity withProfile(final EnterpriseProfileEntity profile) {
		this.profile = profile;
		return this;
	}

	public String getCode() {
		return code;
	}

	public void setCode(final String code) {
		this.code = code;
	}

	public EnterpriseProceedingEntity withCode(final String code) {
		this.code = code;
		return this;
	}

	public String getName() {
		return name;
	}

	public void setName(final String name) {
		this.name = name;
	}

	public EnterpriseProceedingEntity withName(final String name) {
		this.name = name;
		return this;
	}

	public LocalDate getStarted() {
		return started;
	}

	public void setStarted(final LocalDate started) {
		this.started = started;
	}

	public EnterpriseProceedingEntity withStarted(final LocalDate started) {
		this.started = started;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public EnterpriseProceedingEntity withCreated(final OffsetDateTime created) {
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
		final var that = (EnterpriseProceedingEntity) o;
		return Objects.equals(id, that.id)
			&& Objects.equals(idOf(profile), idOf(that.profile))
			&& Objects.equals(code, that.code)
			&& Objects.equals(name, that.name)
			&& Objects.equals(started, that.started)
			&& Objects.equals(created, that.created);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, idOf(profile), code, name, started, created);
	}

	@Override
	public String toString() {
		return "EnterpriseProceedingEntity{"
			+ "id='" + id + '\''
			+ ", profile='" + idOf(profile) + '\''
			+ ", code='" + code + '\''
			+ ", name='" + name + '\''
			+ ", started=" + started
			+ ", created=" + created
			+ '}';
	}

	private static String idOf(final EnterpriseProfileEntity entity) {
		return entity == null ? null : entity.getCustomerId();
	}
}
