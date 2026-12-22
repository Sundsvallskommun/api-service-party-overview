package se.sundsvall.partyoverview.service.enterprise;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Order;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.api.model.EnterpriseProfile;
import se.sundsvall.partyoverview.api.model.Workplace;
import se.sundsvall.partyoverview.integration.db.EnterpriseProceedingRepository;
import se.sundsvall.partyoverview.integration.db.EnterpriseProfileRepository;
import se.sundsvall.partyoverview.integration.db.EnterpriseWorkplaceAddressRepository;
import se.sundsvall.partyoverview.integration.db.EnterpriseWorkplaceRepository;
import se.sundsvall.partyoverview.integration.db.EnterpriseWorkplaceSniCodeRepository;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceAddressEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceSniCodeEntity;
import se.sundsvall.partyoverview.integration.db.util.EnterpriseSniCodeUtil;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;
import static se.sundsvall.partyoverview.service.mapper.AddressMapper.toAddresses;
import static se.sundsvall.partyoverview.service.mapper.EnterpriseMapper.toEnterpriseProfile;
import static se.sundsvall.partyoverview.service.mapper.EnterpriseMapper.toWorkplace;

/**
 * Reads companies' profiles from LegalEntity, as they are stored, with their workplaces, proceedings and SNI codes.
 * Must be called in a transaction.
 */
@Component
public class EnterpriseProfileReader {

	private static final Sort WORKPLACE_ORDER = Sort.by(Order.desc("mainWorkplace"), Order.asc("name").nullsLast(), Order.asc("id"));

	private final EnterpriseProfileRepository enterpriseProfileRepository;
	private final EnterpriseProceedingRepository enterpriseProceedingRepository;
	private final EnterpriseWorkplaceRepository enterpriseWorkplaceRepository;
	private final EnterpriseWorkplaceAddressRepository enterpriseWorkplaceAddressRepository;
	private final EnterpriseWorkplaceSniCodeRepository enterpriseWorkplaceSniCodeRepository;

	public EnterpriseProfileReader(final EnterpriseProfileRepository enterpriseProfileRepository, final EnterpriseProceedingRepository enterpriseProceedingRepository,
		final EnterpriseWorkplaceRepository enterpriseWorkplaceRepository, final EnterpriseWorkplaceAddressRepository enterpriseWorkplaceAddressRepository,
		final EnterpriseWorkplaceSniCodeRepository enterpriseWorkplaceSniCodeRepository) {
		this.enterpriseProfileRepository = enterpriseProfileRepository;
		this.enterpriseProceedingRepository = enterpriseProceedingRepository;
		this.enterpriseWorkplaceRepository = enterpriseWorkplaceRepository;
		this.enterpriseWorkplaceAddressRepository = enterpriseWorkplaceAddressRepository;
		this.enterpriseWorkplaceSniCodeRepository = enterpriseWorkplaceSniCodeRepository;
	}

	/**
	 * Reads the company's profile with its proceedings, and its SNI codes worked out from the workplaces' codes with
	 * {@link EnterpriseSniCodeUtil}.
	 *
	 * @param  customerId the company's id
	 * @return            the profile, or empty when the company has none, as a private customer
	 */
	public Optional<EnterpriseProfile> readProfile(final String customerId) {
		return enterpriseProfileRepository.findById(customerId)
			.map(profile -> toEnterpriseProfile(profile,
				enterpriseProceedingRepository.findByProfileCustomerIdOrderByStartedAscIdAsc(customerId),
				EnterpriseSniCodeUtil.of(enterpriseWorkplaceSniCodeRepository.findByWorkplaceProfileCustomerId(customerId))));
	}

	/**
	 * Reads a page of the company's workplaces, each with its addresses and SNI codes: the main workplace first, then by
	 * name, a workplace without a name last, and then by id. The addresses and codes of the page are read with one query
	 * each.
	 *
	 * @param  customerId the company's id
	 * @param  pageable   the page, whose order is replaced by the workplaces' order
	 * @return            the page, empty when the company has no profile, as a private customer
	 */
	public Page<Workplace> readWorkplaces(final String customerId, final Pageable pageable) {
		final var page = enterpriseWorkplaceRepository.findByProfileCustomerId(customerId, PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), WORKPLACE_ORDER));
		if (page.isEmpty()) {
			return new PageImpl<>(List.of(), page.getPageable(), page.getTotalElements());
		}
		final var workplaceIds = page.map(EnterpriseWorkplaceEntity::getId).toList();
		final var addresses = enterpriseWorkplaceAddressRepository.findByWorkplaceIdInOrderByAddressStreetAscIdAsc(workplaceIds).stream()
			.collect(groupingBy(address -> address.getWorkplace().getId(), mapping(EnterpriseWorkplaceAddressEntity::getAddress, toList())));
		final var sniCodes = enterpriseWorkplaceSniCodeRepository.findByWorkplaceIdInOrderByOrdinalAsc(workplaceIds).stream()
			.collect(groupingBy(sniCode -> sniCode.getWorkplace().getId()));
		return page.map(workplace -> toWorkplace(workplace,
			toAddresses(addresses.getOrDefault(workplace.getId(), List.of())),
			sniCodes.getOrDefault(workplace.getId(), List.<EnterpriseWorkplaceSniCodeEntity>of())));
	}
}
