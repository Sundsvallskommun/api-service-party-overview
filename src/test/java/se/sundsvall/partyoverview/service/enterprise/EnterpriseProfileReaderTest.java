package se.sundsvall.partyoverview.service.enterprise;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import se.sundsvall.partyoverview.api.model.Address;
import se.sundsvall.partyoverview.api.model.SniCode;
import se.sundsvall.partyoverview.api.model.Workplace;
import se.sundsvall.partyoverview.integration.db.EnterpriseProceedingRepository;
import se.sundsvall.partyoverview.integration.db.EnterpriseProfileRepository;
import se.sundsvall.partyoverview.integration.db.EnterpriseWorkplaceAddressRepository;
import se.sundsvall.partyoverview.integration.db.EnterpriseWorkplaceRepository;
import se.sundsvall.partyoverview.integration.db.EnterpriseWorkplaceSniCodeRepository;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseProceedingEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseProfileEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceAddressEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceSniCodeEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POSTAL_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.VISITING_ADDRESS;

@ExtendWith(MockitoExtension.class)
class EnterpriseProfileReaderTest {

	private static final String CUSTOMER_ID = "customer-id";
	private static final Sort WORKPLACE_ORDER = Sort.by(Sort.Order.desc("mainWorkplace"), Sort.Order.asc("name").nullsLast(), Sort.Order.asc("id"));

	@Mock
	private EnterpriseProfileRepository enterpriseProfileRepositoryMock;

	@Mock
	private EnterpriseProceedingRepository enterpriseProceedingRepositoryMock;

	@Mock
	private EnterpriseWorkplaceRepository enterpriseWorkplaceRepositoryMock;

	@Mock
	private EnterpriseWorkplaceAddressRepository enterpriseWorkplaceAddressRepositoryMock;

	@Mock
	private EnterpriseWorkplaceSniCodeRepository enterpriseWorkplaceSniCodeRepositoryMock;

	@InjectMocks
	private EnterpriseProfileReader enterpriseProfileReader;

	@AfterEach
	void verifyNoOtherCalls() {
		verifyNoMoreInteractions(enterpriseProfileRepositoryMock, enterpriseProceedingRepositoryMock, enterpriseWorkplaceRepositoryMock, enterpriseWorkplaceAddressRepositoryMock,
			enterpriseWorkplaceSniCodeRepositoryMock);
	}

	@Test
	void readProfile() {
		final var main = EnterpriseWorkplaceEntity.create().withId("w1").withOrdinal(0).withMainWorkplace(true).withEmployeeSizeCode("2");
		final var large = EnterpriseWorkplaceEntity.create().withId("w2").withOrdinal(1).withEmployeeSizeCode("6");
		when(enterpriseProfileRepositoryMock.findById(CUSTOMER_ID)).thenReturn(Optional.of(EnterpriseProfileEntity.create().withCompanyForm("Aktiebolag")));
		when(enterpriseProceedingRepositoryMock.findByProfileCustomerIdOrderByStartedAscIdAsc(CUSTOMER_ID)).thenReturn(List.of(EnterpriseProceedingEntity.create().withCode("KK")));
		when(enterpriseWorkplaceSniCodeRepositoryMock.findByWorkplaceProfileCustomerId(CUSTOMER_ID)).thenReturn(List.of(
			sniCode(large, 0, "72190"), sniCode(main, 0, "70100"), sniCode(large, 1, "70100")));

		final var profile = enterpriseProfileReader.readProfile(CUSTOMER_ID);

		assertThat(profile).hasValueSatisfying(value -> {
			assertThat(value.getCompanyForm()).isEqualTo("Aktiebolag");
			assertThat(value.getProceedings()).extracting("code").containsExactly("KK");
			assertThat(value.getSniCodes()).extracting(SniCode::getCode).containsExactly("70100", "72190");
		});
	}

	@Test
	void readProfileOfCustomerWithoutProfile() {
		when(enterpriseProfileRepositoryMock.findById(CUSTOMER_ID)).thenReturn(Optional.empty());

		assertThat(enterpriseProfileReader.readProfile(CUSTOMER_ID)).isEmpty();
	}

	@Test
	void readWorkplaces() {
		final var main = EnterpriseWorkplaceEntity.create().withId("w1").withMainWorkplace(true).withCfarNumber("31107162");
		final var other = EnterpriseWorkplaceEntity.create().withId("w2").withName("Merlo").withCfarNumber("53616470");
		final var pageable = PageRequest.of(0, 2);
		final var expectedPageable = PageRequest.of(0, 2, WORKPLACE_ORDER);
		when(enterpriseWorkplaceRepositoryMock.findByProfileCustomerId(CUSTOMER_ID, expectedPageable)).thenReturn(new PageImpl<>(List.of(main, other), expectedPageable, 3));
		when(enterpriseWorkplaceAddressRepositoryMock.findByWorkplaceIdInOrderByAddressStreetAscIdAsc(List.of("w1", "w2"))).thenReturn(List.of(
			EnterpriseWorkplaceAddressEntity.create().withWorkplace(other).withAddress(AddressEmbeddable.create().withAddressType(VISITING_ADDRESS).withStreet("A-gatan 1")),
			EnterpriseWorkplaceAddressEntity.create().withWorkplace(other).withAddress(AddressEmbeddable.create().withAddressType(POSTAL_ADDRESS).withStreet("B-gatan 1"))));
		when(enterpriseWorkplaceSniCodeRepositoryMock.findByWorkplaceIdInOrderByOrdinalAsc(List.of("w1", "w2"))).thenReturn(List.of(
			sniCode(main, 0, "70100"), sniCode(other, 0, "91012"), sniCode(other, 1, "70100")));

		final var page = enterpriseProfileReader.readWorkplaces(CUSTOMER_ID, pageable);

		assertThat(page.getTotalElements()).isEqualTo(3);
		assertThat(page.getContent()).extracting(Workplace::getCfarNumber).containsExactly("31107162", "53616470");
		assertThat(page.getContent().getFirst().getAddresses()).isEmpty();
		assertThat(page.getContent().getFirst().getSniCodes()).extracting(SniCode::getCode).containsExactly("70100");
		assertThat(page.getContent().getLast().getAddresses()).extracting(Address::getType).containsExactly("POSTAL_ADDRESS", "VISITING_ADDRESS");
		assertThat(page.getContent().getLast().getSniCodes()).extracting(SniCode::getCode).containsExactly("91012", "70100");
	}

	@Test
	void readWorkplacesOfCustomerWithoutWorkplaces() {
		final var pageable = PageRequest.of(3, 10);
		final var expectedPageable = PageRequest.of(3, 10, WORKPLACE_ORDER);
		when(enterpriseWorkplaceRepositoryMock.findByProfileCustomerId(CUSTOMER_ID, expectedPageable)).thenReturn(new PageImpl<>(List.of(), expectedPageable, 12));

		final var page = enterpriseProfileReader.readWorkplaces(CUSTOMER_ID, pageable);

		assertThat(page.getContent()).isEmpty();
		assertThat(page.getTotalElements()).isEqualTo(12);
		assertThat(page.getNumber()).isEqualTo(3);
		verify(enterpriseWorkplaceRepositoryMock).findByProfileCustomerId(CUSTOMER_ID, expectedPageable);
		verifyNoInteractions(enterpriseWorkplaceAddressRepositoryMock, enterpriseWorkplaceSniCodeRepositoryMock);
	}

	private static EnterpriseWorkplaceSniCodeEntity sniCode(final EnterpriseWorkplaceEntity workplace, final int ordinal, final String code) {
		return EnterpriseWorkplaceSniCodeEntity.create().withWorkplace(workplace).withOrdinal(ordinal).withSniCode(code);
	}
}
