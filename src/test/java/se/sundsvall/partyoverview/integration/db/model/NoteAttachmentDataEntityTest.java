package se.sundsvall.partyoverview.integration.db.model;

import java.time.OffsetDateTime;
import java.util.Random;
import javax.sql.rowset.serial.SerialBlob;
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

class NoteAttachmentDataEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
		registerValueGenerator(() -> NoteAttachmentEntity.create().withId(randomUUID().toString()), NoteAttachmentEntity.class);
	}

	@Test
	void testBean() {
		assertThat(NoteAttachmentDataEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToStringExcluding("noteAttachment")));
	}

	@Test
	void testBuilderMethods() throws Exception {
		final var noteAttachmentId = "2618b6c9-70b1-44b1-b0b4-a288efe2eb35";
		final var noteAttachment = NoteAttachmentEntity.create().withId("11a3e44d-8b01-40c5-a20d-2a3807da5552");
		final var data = new SerialBlob(new byte[] {
			1, 2, 3
		});
		final var created = now().minusDays(4);

		final var entity = NoteAttachmentDataEntity.create()
			.withNoteAttachmentId(noteAttachmentId)
			.withNoteAttachment(noteAttachment)
			.withData(data)
			.withCreated(created);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getNoteAttachmentId()).isEqualTo(noteAttachmentId);
		assertThat(entity.getNoteAttachment()).isEqualTo(noteAttachment);
		assertThat(entity.getData()).isEqualTo(data);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.toString()).contains("noteAttachment='" + noteAttachment.getId() + "'");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(NoteAttachmentDataEntity.create()).hasAllNullFieldsOrProperties();
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = NoteAttachmentDataEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
	}
}
