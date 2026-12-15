package se.sundsvall.partyoverview.service;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.api.model.PartyRole;
import se.sundsvall.partyoverview.api.model.SourcePartyRoles;
import se.sundsvall.partyoverview.integration.db.DeadlockRetry;
import se.sundsvall.partyoverview.integration.db.PartyRoleRepository;
import se.sundsvall.partyoverview.integration.db.model.PartyRoleEntity;
import se.sundsvall.partyoverview.integration.rabbitmq.SourceProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.CUSTOMER;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.UNCLASSIFIED;

@ExtendWith(MockitoExtension.class)
class PartyRoleServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String SOURCE = "CASE_DATA";
	private static final String SENT_BY = "joe01doe";

	@Mock
	private PartyRoleRepository partyRoleRepositoryMock;

	@Mock
	private PlatformTransactionManager transactionManagerMock;

	@Captor
	private ArgumentCaptor<List<PartyRoleEntity>> entitiesCaptor;

	private PartyRoleService service;

	@BeforeEach
	void setup() {
		service = new PartyRoleService(partyRoleRepositoryMock, new DeadlockRetry(transactionManagerMock), new SourceProperties(Map.of(SOURCE, "queue")));
	}

	@Test
	void getPartyRoles() {
		when(partyRoleRepositoryMock.findByMunicipalityIdOrderBySourceAscNamespaceKeyAscRoleKeyAsc(MUNICIPALITY_ID))
			.thenReturn(List.of(PartyRoleEntity.create().withSource(SOURCE).withRole("APPLICANT").withClassification(CUSTOMER)));

		assertThat(service.getPartyRoles(MUNICIPALITY_ID)).containsExactly(
			SourcePartyRoles.create().withSource(SOURCE).withRoles(List.of(partyRole(null, "APPLICANT"))));
	}

	@Test
	void getPartyRolesOfSource() {
		when(partyRoleRepositoryMock.findByMunicipalityIdAndSourceOrderByNamespaceKeyAscRoleKeyAsc(MUNICIPALITY_ID, SOURCE)).thenReturn(List.of(
			PartyRoleEntity.create().withSource(SOURCE).withRole("APPLICANT").withClassification(CUSTOMER),
			PartyRoleEntity.create().withSource(SOURCE).withNamespace("CONTACTCENTER").withRole("NEW").withClassification(UNCLASSIFIED)));

		assertThat(service.getPartyRoles(MUNICIPALITY_ID, SOURCE)).containsExactly(
			partyRole(null, "APPLICANT"),
			PartyRole.create().withNamespace("CONTACTCENTER").withRole("NEW").withClassification("UNCLASSIFIED"));
	}

	@Test
	void getPartyRolesOfConfiguredSourceWithoutRoles() {
		assertThat(service.getPartyRoles(MUNICIPALITY_ID, SOURCE)).isEmpty();

		verify(partyRoleRepositoryMock).findByMunicipalityIdAndSourceOrderByNamespaceKeyAscRoleKeyAsc(MUNICIPALITY_ID, SOURCE);
	}

	@Test
	void getPartyRolesOfRemovedSourceThatLeftRoles() {
		when(partyRoleRepositoryMock.findByMunicipalityIdAndSourceOrderByNamespaceKeyAscRoleKeyAsc(MUNICIPALITY_ID, "REMOVED_SOURCE"))
			.thenReturn(List.of(PartyRoleEntity.create().withSource("REMOVED_SOURCE").withRole("APPLICANT").withClassification(CUSTOMER)));

		assertThat(service.getPartyRoles(MUNICIPALITY_ID, "REMOVED_SOURCE")).containsExactly(partyRole(null, "APPLICANT"));
	}

	@Test
	void getPartyRolesOfUnknownSourceWithoutRoles() {
		assertThatThrownBy(() -> service.getPartyRoles(MUNICIPALITY_ID, "UNKNOWN"))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(NOT_FOUND);
				assertThat(problem.getDetail()).isEqualTo("Unknown source 'UNKNOWN'");
			});
	}

	@Test
	void replaceDeletesAndCreatesInOneTransaction() {
		when(transactionManagerMock.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

		service.replacePartyRoles(MUNICIPALITY_ID, SOURCE, List.of(partyRole("CONTACTCENTER", " APPLICANT ")), SENT_BY);

		final var inOrder = inOrder(transactionManagerMock, partyRoleRepositoryMock);
		inOrder.verify(transactionManagerMock).getTransaction(any());
		inOrder.verify(partyRoleRepositoryMock).deleteAllByMunicipalityIdAndSource(MUNICIPALITY_ID, SOURCE);
		inOrder.verify(partyRoleRepositoryMock).saveAllAndFlush(entitiesCaptor.capture());
		inOrder.verify(transactionManagerMock).commit(any());
		inOrder.verifyNoMoreInteractions();
		assertThat(entitiesCaptor.getValue()).containsExactly(PartyRoleEntity.create()
			.withMunicipalityId(MUNICIPALITY_ID)
			.withSource(SOURCE)
			.withNamespace("CONTACTCENTER")
			.withRole("APPLICANT")
			.withClassification(CUSTOMER)
			.withCreatedBy(SENT_BY));
	}

	@Test
	void replaceAcceptsTheSameRoleInDifferentNamespaces() {
		when(transactionManagerMock.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

		service.replacePartyRoles(MUNICIPALITY_ID, SOURCE, List.of(partyRole(null, "A"), partyRole("NS_A", "A"), partyRole("NS_B", "A")), SENT_BY);

		verify(partyRoleRepositoryMock).saveAllAndFlush(entitiesCaptor.capture());
		assertThat(entitiesCaptor.getValue())
			.extracting(PartyRoleEntity::getNamespace, PartyRoleEntity::getRole)
			.containsExactly(tuple(null, "A"), tuple("NS_A", "A"), tuple("NS_B", "A"));
	}

	/**
	 * The entities of the failed attempt already have ids, so saving them again would make Spring Data merge them.
	 */
	@Test
	void replaceIsRunAgainWithNewEntitiesAfterDeadlock() {
		when(transactionManagerMock.getTransaction(any())).thenReturn(new SimpleTransactionStatus(), new SimpleTransactionStatus());
		when(partyRoleRepositoryMock.saveAllAndFlush(any()))
			.thenThrow(new CannotAcquireLockException("deadlock"))
			.thenReturn(List.of());

		service.replacePartyRoles(MUNICIPALITY_ID, SOURCE, List.of(partyRole(null, "APPLICANT")), SENT_BY);

		verify(partyRoleRepositoryMock, times(2)).deleteAllByMunicipalityIdAndSource(MUNICIPALITY_ID, SOURCE);
		verify(partyRoleRepositoryMock, times(2)).saveAllAndFlush(entitiesCaptor.capture());
		verify(transactionManagerMock).rollback(any());
		verify(transactionManagerMock).commit(any());
		final var attempts = entitiesCaptor.getAllValues();
		assertThat(attempts.getFirst().getFirst()).isNotSameAs(attempts.getLast().getFirst());
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"UNKNOWN", "case_data"
	})
	void replaceRejectsUnknownSource(final String source) {
		final var partyRoles = List.of(partyRole(null, "APPLICANT"));

		assertThatThrownBy(() -> service.replacePartyRoles(MUNICIPALITY_ID, source, partyRoles, SENT_BY))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(BAD_REQUEST);
				assertThat(problem.getDetail()).isEqualTo("Unknown source '" + source + "'");
			});

		verifyNoInteractions(partyRoleRepositoryMock, transactionManagerMock);
	}

	@Test
	void replaceWithEmptyListAcceptsUnknownSource() {
		when(transactionManagerMock.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

		service.replacePartyRoles(MUNICIPALITY_ID, "REMOVED_SOURCE", List.of(), SENT_BY);

		verify(partyRoleRepositoryMock).deleteAllByMunicipalityIdAndSource(MUNICIPALITY_ID, "REMOVED_SOURCE");
		verify(partyRoleRepositoryMock).saveAllAndFlush(List.of());
		verify(transactionManagerMock).commit(any());
	}

	@ParameterizedTest
	@MethodSource("duplicates")
	void replaceRejectsTheSameRoleTwice(final PartyRole first, final PartyRole second, final String expectedRole) {
		final var partyRoles = List.of(first, partyRole(null, "OTHER"), second);

		assertThatThrownBy(() -> service.replacePartyRoles(MUNICIPALITY_ID, SOURCE, partyRoles, SENT_BY))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(BAD_REQUEST);
				assertThat(problem.getDetail()).isEqualTo("The same role occurs more than once with the same namespace, regardless of case: [" + expectedRole + "]");
			});

		verifyNoInteractions(partyRoleRepositoryMock, transactionManagerMock);
	}

	private static Stream<Arguments> duplicates() {
		return Stream.of(
			arguments(partyRole(null, "A"), partyRole(null, "A"), "'a'"),
			arguments(partyRole(null, "Å"), partyRole(null, " å "), "'å'"),
			arguments(partyRole(null, ""), partyRole(null, "  "), "''"),
			arguments(partyRole("MY_NS", "A"), partyRole("my_ns", "A"), "'a' (namespace 'my_ns')"));
	}

	private static PartyRole partyRole(final String namespace, final String role) {
		return PartyRole.create().withNamespace(namespace).withRole(role).withClassification("CUSTOMER");
	}
}
