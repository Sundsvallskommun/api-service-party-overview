package se.sundsvall.partyoverview.integration.db.model;

import java.time.OffsetDateTime;
import java.util.Random;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanToStringExcluding;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static com.google.code.beanmatchers.BeanMatchers.registerValueGenerator;
import static java.time.OffsetDateTime.now;
import static java.time.temporal.ChronoUnit.MILLIS;
import static java.time.temporal.ChronoUnit.SECONDS;
import static java.util.UUID.randomUUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class NoteAttachmentEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
		registerValueGenerator(() -> NoteEntity.create().withId(randomUUID().toString()), NoteEntity.class);
	}

	@Test
	void testBean() {
		assertThat(NoteAttachmentEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToStringExcluding("note")));
	}

	@Test
	void testBuilderMethods() {
		final var id = "3d2d454a-590a-42b6-a87d-1b1db10b0068";
		final var note = NoteEntity.create().withId("6d12a81a-e3b0-45df-93f6-e31f9515712a");
		final var fileName = "fileName";
		final var mimeType = "mimeType";
		final var fileSize = 5L;
		final var created = now().minusDays(6);
		final var createdBy = "createdBy";

		final var entity = NoteAttachmentEntity.create()
			.withId(id)
			.withNote(note)
			.withFileName(fileName)
			.withMimeType(mimeType)
			.withFileSize(fileSize)
			.withCreated(created)
			.withCreatedBy(createdBy);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getId()).isEqualTo(id);
		assertThat(entity.getNote()).isEqualTo(note);
		assertThat(entity.getFileName()).isEqualTo(fileName);
		assertThat(entity.getMimeType()).isEqualTo(mimeType);
		assertThat(entity.getFileSize()).isEqualTo(fileSize);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.getCreatedBy()).isEqualTo(createdBy);
		assertThat(entity.toString()).contains("note='" + note.getId() + "'");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(NoteAttachmentEntity.create()).hasAllNullFieldsOrPropertiesExcept("fileSize");
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = NoteAttachmentEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
	}
}
