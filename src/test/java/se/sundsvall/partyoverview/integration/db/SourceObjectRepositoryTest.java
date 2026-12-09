package se.sundsvall.partyoverview.integration.db;

import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.partyoverview.integration.db.model.SourceObjectEntity;

import static java.time.ZoneOffset.ofHours;
import static java.time.temporal.ChronoUnit.MILLIS;
import static java.util.UUID.randomUUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;
import static org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED;
import static se.sundsvall.partyoverview.integration.db.LockProbe.isLocked;
import static se.sundsvall.partyoverview.integration.db.model.ObjectType.CUSTOMER;
import static se.sundsvall.partyoverview.integration.db.model.ObjectType.ERRAND;

@DataJpaTest
@AutoConfigureTestDatabase(replace = NONE)
@ActiveProfiles("junit")
class SourceObjectRepositoryTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String SOURCE = "CASE_DATA";

	@Autowired
	private SourceObjectRepository sourceObjectRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private EntityManager entityManager;

	@Test
	void insertIfAbsentCreatesRow() {
		final var sourceObject = sourceObject(randomUUID().toString()).withModified(OffsetDateTime.now());

		sourceObjectRepository.insertIfAbsent(sourceObject);
		entityManager.clear();

		final var stored = find(sourceObject.getObjectId()).orElseThrow();
		assertThat(stored)
			.usingRecursiveComparison()
			.withComparatorForType(OffsetDateTime.timeLineOrder(), OffsetDateTime.class)
			.ignoringFields("modified")
			.isEqualTo(sourceObject);
		assertThat(stored.getModified()).isNull();
	}

	@Test
	void insertIfAbsentLeavesExistingRowUnchanged() {
		final var objectId = randomUUID().toString();
		final var existing = sourceObject(objectId);
		final var duplicate = sourceObject(objectId)
			.withVersion(existing.getVersion() + 1)
			.withDeleted(true)
			.withCreated(existing.getCreated().plusDays(1));

		sourceObjectRepository.insertIfAbsent(existing);
		sourceObjectRepository.insertIfAbsent(duplicate);
		entityManager.clear();

		assertThat(find(objectId).orElseThrow())
			.usingRecursiveComparison()
			.withComparatorForType(OffsetDateTime.timeLineOrder(), OffsetDateTime.class)
			.isEqualTo(existing);
		assertThat(jdbcTemplate.queryForObject("select count(*) from source_object where object_id = ?", Integer.class, objectId)).isOne();
	}

	@Test
	void insertIfAbsentKeepsObjectTypesAndSourcesApart() {
		final var objectId = randomUUID().toString();

		sourceObjectRepository.insertIfAbsent(sourceObject(objectId));
		sourceObjectRepository.insertIfAbsent(sourceObject(objectId).withObjectType(CUSTOMER));
		sourceObjectRepository.insertIfAbsent(sourceObject(objectId).withSource("BYGGR"));

		assertThat(jdbcTemplate.queryForObject("select count(*) from source_object where object_id = ?", Integer.class, objectId)).isEqualTo(3);
	}

	@Test
	@Transactional(propagation = NOT_SUPPORTED)
	void findForUpdateLocksRowUntilTransactionEnds() {
		final var sourceObject = sourceObject(randomUUID().toString());
		final var template = new TransactionTemplate(transactionManager);
		template.executeWithoutResult(_ -> sourceObjectRepository.insertIfAbsent(sourceObject));

		try {
			template.executeWithoutResult(_ -> {
				find(sourceObject.getObjectId()).orElseThrow();

				assertThat(isLocked(jdbcTemplate, "source_object", sourceObject.getId())).isTrue();
			});

			assertThat(isLocked(jdbcTemplate, "source_object", sourceObject.getId())).isFalse();
		} finally {
			jdbcTemplate.update("delete from source_object where object_id = ?", sourceObject.getObjectId());
		}
	}

	private Optional<SourceObjectEntity> find(final String objectId) {
		return sourceObjectRepository.findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdAndSource(MUNICIPALITY_ID, ERRAND, objectId, SOURCE);
	}

	private static SourceObjectEntity sourceObject(final String objectId) {
		return SourceObjectEntity.create()
			.withId(randomUUID().toString())
			.withMunicipalityId(MUNICIPALITY_ID)
			.withObjectType(ERRAND)
			.withSource(SOURCE)
			.withObjectId(objectId)
			.withVersion(1_700_000_000_000L)
			.withDeleted(false)
			.withCreated(OffsetDateTime.now(ofHours(-4)).truncatedTo(MILLIS));
	}
}
