package se.sundsvall.partyoverview.integration.db.model;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.MapsId;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.hibernate.annotations.UuidGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.util.ClassUtils;

import static org.assertj.core.api.Assertions.assertThat;

class AbstractAssignedIdEntityTest {

	@Test
	void entityIsNewUntilStored() {
		final var entity = SearchIndexQueueEntity.create().withCustomerId("1148c2cf-b87b-43c9-9a69-e566854819ac");

		assertThat(entity.isNew()).isTrue();

		entity.onStored();

		assertThat(entity.isNew()).isFalse();
	}

	@Test
	void everyEntityWithIdSetByCallerExtendsAbstractAssignedIdEntity() {
		final var assignedIdEntities = entities().stream()
			.filter(type -> idField(type).filter(AbstractAssignedIdEntityTest::isSetByCaller).isPresent())
			.filter(type -> fields(type).stream().noneMatch(field -> field.isAnnotationPresent(MapsId.class)))
			.toList();

		assertThat(assignedIdEntities).contains(SearchIndexQueueEntity.class, SniClassificationEntity.class)
			.allSatisfy(type -> assertThat(AbstractAssignedIdEntity.class).isAssignableFrom(type));
	}

	private static List<Class<?>> entities() {
		final var scanner = new ClassPathScanningCandidateComponentProvider(false);
		scanner.addIncludeFilter(new AnnotationTypeFilter(Entity.class));
		return scanner.findCandidateComponents(AbstractAssignedIdEntity.class.getPackageName()).stream()
			.<Class<?>>map(definition -> ClassUtils.resolveClassName(definition.getBeanClassName(), null))
			.toList();
	}

	private static Optional<Field> idField(final Class<?> type) {
		return fields(type).stream().filter(field -> field.isAnnotationPresent(Id.class)).findFirst();
	}

	private static boolean isSetByCaller(final Field idField) {
		return !idField.isAnnotationPresent(GeneratedValue.class) && !idField.isAnnotationPresent(UuidGenerator.class);
	}

	private static List<Field> fields(final Class<?> type) {
		final var fields = new ArrayList<Field>();
		for (var current = type; current != null; current = current.getSuperclass()) {
			fields.addAll(List.of(current.getDeclaredFields()));
		}
		return fields;
	}
}
