package se.sundsvall.partyoverview.integration.db;

import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.partyoverview.integration.db.model.SourceObjectEntity;

import static java.util.UUID.randomUUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hibernate.exception.ConstraintViolationException.ConstraintKind.UNIQUE;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;
import static org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED;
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
	void findForUpdateReadsCreatedRow() {
		final var sourceObject = sourceObject(randomUUID().toString());

		sourceObjectRepository.saveAndFlush(sourceObject);
		entityManager.clear();

		final var stored = find(sourceObject.getObjectId()).orElseThrow();
		assertThat(stored)
			.usingRecursiveComparison()
			.withComparatorForType(OffsetDateTime.timeLineOrder(), OffsetDateTime.class)
			.isEqualTo(sourceObject);
		assertThat(stored.getCreated()).isNotNull();
		assertThat(stored.getModified()).isNull();
	}

	@Test
	void secondRowForSameObjectAndSourceGivesDuplicateKey() {
		final var objectId = randomUUID().toString();
		sourceObjectRepository.saveAndFlush(sourceObject(objectId));
		final var duplicate = sourceObject(objectId).withVersion(2).withDeleted(true);

		assertThatThrownBy(() -> sourceObjectRepository.saveAndFlush(duplicate))
			.isInstanceOf(DataIntegrityViolationException.class)
			.cause().isInstanceOfSatisfying(ConstraintViolationException.class, violation -> assertThat(violation.getKind()).isEqualTo(UNIQUE));
	}

	@Test
	void uniqueKeyKeepsObjectTypesAndSourcesApart() {
		final var objectId = randomUUID().toString();

		sourceObjectRepository.saveAndFlush(sourceObject(objectId));
		sourceObjectRepository.saveAndFlush(sourceObject(objectId).withObjectType(CUSTOMER));
		sourceObjectRepository.saveAndFlush(sourceObject(objectId).withSource("BYGGR"));

		assertThat(jdbcTemplate.queryForObject("select count(*) from source_object where object_id = ?", Integer.class, objectId)).isEqualTo(3);
	}

	@Test
	void existsCountsOnlyRowsThatAreNoTombstones() {
		final var partyId = randomUUID().toString();
		sourceObjectRepository.saveAndFlush(sourceObject(partyId).withObjectType(CUSTOMER).withDeleted(true));

		assertThat(sourceObjectRepository.existsByMunicipalityIdAndObjectTypeAndObjectIdAndDeletedFalse(MUNICIPALITY_ID, CUSTOMER, partyId)).isFalse();

		sourceObjectRepository.saveAndFlush(sourceObject(partyId).withObjectType(CUSTOMER).withSource("BYGGR"));

		assertThat(sourceObjectRepository.existsByMunicipalityIdAndObjectTypeAndObjectIdAndDeletedFalse(MUNICIPALITY_ID, CUSTOMER, partyId)).isTrue();
	}

	@Test
	@Transactional(propagation = NOT_SUPPORTED)
	void findForUpdateLocksRowUntilTransactionEnds() {
		final var template = new TransactionTemplate(transactionManager);
		final var sourceObject = template.execute(_ -> sourceObjectRepository.saveAndFlush(sourceObject(randomUUID().toString())));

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

	@Test
	@Transactional(propagation = NOT_SUPPORTED)
	void createdRowIsLockedUntilTransactionEnds() {
		final var objectId = randomUUID().toString();
		final var template = new TransactionTemplate(transactionManager);

		try {
			final var id = template.execute(_ -> {
				final var created = find(objectId).orElseGet(() -> sourceObjectRepository.saveAndFlush(sourceObject(objectId)));

				assertThat(isLocked(jdbcTemplate, "source_object", created.getId())).isTrue();
				return created.getId();
			});

			assertThat(isLocked(jdbcTemplate, "source_object", id)).isFalse();
		} finally {
			jdbcTemplate.update("delete from source_object where object_id = ?", objectId);
		}
	}

	@Test
	@Transactional(propagation = NOT_SUPPORTED)
	void findForUpdateOfEverySourceLocksTheObjectsRowsInSourceOrder() {
		final var partyId = randomUUID().toString();
		final var template = new TransactionTemplate(transactionManager);
		final var rows = template.execute(_ -> List.of(
			sourceObjectRepository.saveAndFlush(sourceObject(partyId).withObjectType(CUSTOMER).withSource("SUPPORT_MANAGEMENT")),
			sourceObjectRepository.saveAndFlush(sourceObject(partyId).withObjectType(CUSTOMER)),
			sourceObjectRepository.saveAndFlush(sourceObject(partyId))));
		final var readCommitted = new TransactionTemplate(transactionManager);
		readCommitted.setIsolationLevel(ISOLATION_READ_COMMITTED);

		try {
			readCommitted.executeWithoutResult(_ -> {
				final var found = sourceObjectRepository.findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdOrderBySource(MUNICIPALITY_ID, CUSTOMER, partyId);

				assertThat(found).extracting(SourceObjectEntity::getSource).containsExactly(SOURCE, "SUPPORT_MANAGEMENT");
				assertThat(isLocked(jdbcTemplate, "source_object", rows.get(0).getId())).isTrue();
				assertThat(isLocked(jdbcTemplate, "source_object", rows.get(1).getId())).isTrue();
				assertThat(isLocked(jdbcTemplate, "source_object", rows.get(2).getId())).isFalse();
			});

			assertThat(isLocked(jdbcTemplate, "source_object", rows.get(0).getId())).isFalse();
		} finally {
			jdbcTemplate.update("delete from source_object where object_id = ?", partyId);
		}
	}

	private Optional<SourceObjectEntity> find(final String objectId) {
		return sourceObjectRepository.findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdAndSource(MUNICIPALITY_ID, ERRAND, objectId, SOURCE);
	}

	private static SourceObjectEntity sourceObject(final String objectId) {
		return SourceObjectEntity.create()
			.withMunicipalityId(MUNICIPALITY_ID)
			.withObjectType(ERRAND)
			.withSource(SOURCE)
			.withObjectId(objectId)
			.withVersion(1_700_000_000_000L)
			.withDeleted(false);
	}
}
