package se.sundsvall.partyoverview.service.customer;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.integration.citizen.model.Citizen;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.service.model.ContactProtection;
import se.sundsvall.partyoverview.service.model.FetchedProfile;
import se.sundsvall.partyoverview.service.model.LogContext;
import se.sundsvall.partyoverview.service.model.NewCustomer;
import se.sundsvall.partyoverview.service.model.OfficerContact;
import se.sundsvall.partyoverview.service.model.PreparedCustomer;
import se.sundsvall.partyoverview.service.model.RegistryAnswer;
import se.sundsvall.partyoverview.service.model.ResolvedParty.EnterpriseParty;
import se.sundsvall.partyoverview.service.model.ResolvedParty.PrivateParty;
import se.sundsvall.partyoverview.service.party.PartyLookup;
import se.sundsvall.partyoverview.service.party.PartyResolver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POPULATION_REGISTRATION_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.ENTERPRISE;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;
import static se.sundsvall.partyoverview.integration.legalentity.LegalEntityFixtures.SCA_PARTY_ID;
import static se.sundsvall.partyoverview.integration.legalentity.LegalEntityFixtures.scaLegalEntity;

@ExtendWith({
	MockitoExtension.class, OutputCaptureExtension.class
})
class RestCustomerPreparerTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = "8a6a3ef6-e0b0-4e46-b4c0-3a5b1f7c6a10";
	private static final String OWNER_PARTY_ID = "0b6a3ef6-e0b0-4e46-b4c0-3a5b1f7c6a10";
	private static final String OFFICER_PARTY_ID = "1c6a3ef6-e0b0-4e46-b4c0-3a5b1f7c6a10";
	private static final String SOLE_TRADER_PARTY_ID = "ff6a3ef6-e0b0-4e46-b4c0-3a5b1f7c6a10";
	private static final LogContext CONTEXT = LogContext.rest("request-id", "joe01doe");
	private static final OffsetDateTime CHECKED = OffsetDateTime.parse("2026-12-01T10:00:00+01:00");

	@Mock
	private CustomerRepository customerRepository;

	@Mock
	private PartyResolver partyResolver;

	@Mock
	private PartyLookup partyLookup;

	private RestCustomerPreparer preparer() {
		return new RestCustomerPreparer(customerRepository, partyResolver, partyLookup);
	}

	@Test
	void pAnExistingCustomerLooksNothingUp() {
		when(customerRepository.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(customer(PARTY_ID).withPartyType(ENTERPRISE)));

		assertThat(preparer().prepare(MUNICIPALITY_ID, PARTY_ID)).isEqualTo(PreparedCustomer.existing(MUNICIPALITY_ID, PARTY_ID, ENTERPRISE));

		verifyNoInteractions(partyResolver, partyLookup);
	}

	@Test
	void pAPartyThatNobodyKnowsGives404() {
		when(customerRepository.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.empty());
		when(partyResolver.resolve(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.empty());
		final var preparer = preparer();

		assertThatThrownBy(() -> preparer.prepare(MUNICIPALITY_ID, PARTY_ID))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(NOT_FOUND));
	}

	@Test
	void pAPersonKeepsCitizensAnswer() {
		final var citizen = citizen(SECRECY_MARKING);
		when(customerRepository.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.empty());
		when(partyResolver.resolve(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(new PrivateParty(citizen)));

		final var prepared = preparer().prepare(MUNICIPALITY_ID, PARTY_ID);

		assertThat(prepared.partyType()).isEqualTo(PRIVATE);
		assertThat(prepared.party()).isEqualTo(new PrivateParty(citizen));
		assertThat(prepared.newCustomer()).isEqualTo(new NewCustomer(PARTY_ID, false, null));
		assertThat(prepared.registryAnswers()).containsOnlyKeys(PARTY_ID);
		assertThat(prepared.registryAnswers().get(PARTY_ID).protection()).isEqualTo(SECRECY_MARKING);
		assertThat(prepared.registryAnswers().get(PARTY_ID).protectedNr()).isEqualTo("J");
		verifyNoInteractions(partyLookup);
	}

	@Test
	void pACompanyLooksUpItsOwnerAndOfficersAndLogsWhatDidNotAnswer(final CapturedOutput output) {
		final var legalEntity = scaLegalEntity();
		final var profile = new FetchedProfile(legalEntity.profile(), List.of(
			new OfficerContact("Anna", "VD", OFFICER_PARTY_ID, ContactProtection.registry(OFFICER_PARTY_ID)),
			new OfficerContact("Bo", "Ledamot", null, ContactProtection.unverified())), CHECKED);
		final var newCustomer = new NewCustomer(OWNER_PARTY_ID, false, profile);
		final var answers = Map.of(OFFICER_PARTY_ID, new RegistryAnswer(NONE, "N", "N", CHECKED));
		when(customerRepository.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, SCA_PARTY_ID)).thenReturn(Optional.empty());
		when(partyResolver.resolve(MUNICIPALITY_ID, SCA_PARTY_ID)).thenReturn(Optional.of(new EnterpriseParty(legalEntity)));
		when(partyLookup.newEnterprise(eq(MUNICIPALITY_ID), isNull(), eq(Optional.of(legalEntity)), any(), any(), any())).thenAnswer(invocation -> {
			invocation.<Consumer<String>>getArgument(5).accept("Citizen");
			return newCustomer;
		});
		when(partyLookup.registryAnswers(eq(MUNICIPALITY_ID), eq(Set.of(OWNER_PARTY_ID, OFFICER_PARTY_ID)), any())).thenAnswer(invocation -> {
			invocation.<BiConsumer<String, Set<String>>>getArgument(2).accept("Citizen", Set.of(OWNER_PARTY_ID));
			return answers;
		});

		final var prepared = preparer().prepare(MUNICIPALITY_ID, SCA_PARTY_ID);

		assertThat(prepared).isEqualTo(new PreparedCustomer(MUNICIPALITY_ID, SCA_PARTY_ID, ENTERPRISE, new EnterpriseParty(legalEntity), newCustomer, answers));
		assertThat(output.getAll())
			.contains("Citizen did not answer while a new company customer was looked up over REST. Customers concerned: 1, officers concerned: 1")
			.doesNotContain(SCA_PARTY_ID, OWNER_PARTY_ID, OFFICER_PARTY_ID);
	}

	private static Citizen citizen(final ProtectionLevel level) {
		return new Citizen(PARTY_ID, level, "N", "J", " " + "N".repeat(300) + " ", List.of(AddressEmbeddable.create()
			.withAddressType(POPULATION_REGISTRATION_ADDRESS)
			.withStreet("S".repeat(300))
			.withCity("SUNDSVALL")));
	}

	private static CustomerEntity customer(final String partyId) {
		return CustomerEntity.create().withId("id-" + partyId).withMunicipalityId(MUNICIPALITY_ID).withPartyId(partyId).withPartyType(PRIVATE)
			.withProtectionLevel(UNKNOWN);
	}
}
