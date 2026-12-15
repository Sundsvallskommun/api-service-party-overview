package se.sundsvall.partyoverview.service;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.api.model.Engagement;
import se.sundsvall.partyoverview.api.model.HistoryEntry;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.EngagementHistoryRepository;
import se.sundsvall.partyoverview.integration.db.EngagementRepository;
import se.sundsvall.partyoverview.integration.db.EngagementRoleRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementEntity;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.service.mapper.EngagementMapper;
import se.sundsvall.partyoverview.service.model.Contacts;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;
import static se.sundsvall.partyoverview.service.CustomerService.CUSTOMER_NOT_FOUND;
import static se.sundsvall.partyoverview.service.mapper.EngagementMapper.toEngagement;

/**
 * Reads a customer's engagements, each with the customer's contact details and the contact persons in its object, and
 * their history. The contact details of a page are read with one query for the rows.
 */
@Service
@Transactional(readOnly = true)
public class EngagementService {

	private static final String ENGAGEMENT_NOT_FOUND = "The engagement is not found at the customer";

	private final CustomerRepository customerRepository;
	private final EngagementRepository engagementRepository;
	private final EngagementRoleRepository engagementRoleRepository;
	private final EngagementHistoryRepository engagementHistoryRepository;
	private final ContactReader contactReader;

	public EngagementService(final CustomerRepository customerRepository, final EngagementRepository engagementRepository, final EngagementRoleRepository engagementRoleRepository,
		final EngagementHistoryRepository engagementHistoryRepository, final ContactReader contactReader) {
		this.customerRepository = customerRepository;
		this.engagementRepository = engagementRepository;
		this.engagementRoleRepository = engagementRoleRepository;
		this.engagementHistoryRepository = engagementHistoryRepository;
		this.contactReader = contactReader;
	}

	/**
	 * Reads a page of the customer's engagements. With a namespace filter the engagements without a namespace are read
	 * too.
	 *
	 * @param  municipalityId   the municipality
	 * @param  partyId          the customer's partyId, in any case
	 * @param  namespaces       the namespaces whose engagements are read besides the global ones, or empty for all
	 * @param  objectType       the object type of the engagements, or null for all
	 * @param  pageable         the page and its order
	 * @return                  the page
	 * @throws ThrowableProblem 404 when the municipality has no customer with the partyId
	 */
	public Page<Engagement> getEngagements(final String municipalityId, final String partyId, final Collection<String> namespaces, final ObjectType objectType,
		final Pageable pageable) {
		final var customer = findCustomer(municipalityId, partyId);
		final var page = findEngagements(customer.getId(), namespaces, objectType, pageable);
		return page.map(withDetails(customer, page.map(EngagementEntity::getId).toList()));
	}

	/**
	 * @param  municipalityId   the municipality
	 * @param  partyId          the customer's partyId, in any case
	 * @param  engagementId     the engagement's id, in any case
	 * @return                  the engagement, with its contact details
	 * @throws ThrowableProblem 404 when the municipality has no customer with the partyId, or the customer has no
	 *                          engagement with the id
	 */
	public Engagement getEngagement(final String municipalityId, final String partyId, final String engagementId) {
		final var customer = findCustomer(municipalityId, partyId);
		final var engagement = findEngagement(customer, engagementId);
		return withDetails(customer, List.of(engagement.getId())).apply(engagement);
	}

	/**
	 * @param  municipalityId   the municipality
	 * @param  partyId          the customer's partyId, in any case
	 * @param  engagementId     the engagement's id, in any case
	 * @param  pageable         the page and its order
	 * @return                  a page of the engagement's history
	 * @throws ThrowableProblem 404 when the municipality has no customer with the partyId, or the customer has no
	 *                          engagement with the id
	 */
	public Page<HistoryEntry> getHistory(final String municipalityId, final String partyId, final String engagementId, final Pageable pageable) {
		final var engagement = findEngagement(findCustomer(municipalityId, partyId), engagementId);
		return engagementHistoryRepository.findByEngagementId(engagement.getId(), pageable)
			.map(EngagementMapper::toHistoryEntry);
	}

	private Page<EngagementEntity> findEngagements(final String customerId, final Collection<String> namespaces, final ObjectType objectType, final Pageable pageable) {
		if (namespaces.isEmpty()) {
			return objectType == null
				? engagementRepository.findByCustomerId(customerId, pageable)
				: engagementRepository.findByCustomerIdAndObjectType(customerId, objectType, pageable);
		}
		return objectType == null
			? engagementRepository.findByCustomerIdAndNamespaceInOrCustomerIdAndNamespaceIsNull(customerId, namespaces, customerId, pageable)
			: engagementRepository.findByCustomerIdAndObjectTypeAndNamespaceInOrCustomerIdAndObjectTypeAndNamespaceIsNull(customerId, objectType, namespaces, customerId, objectType, pageable);
	}

	/**
	 * Reads the roles and the contact details of the engagements, with one query each, and gives the mapping that adds
	 * them and the customer's protection level to an engagement.
	 */
	private Function<EngagementEntity, Engagement> withDetails(final CustomerEntity customer, final List<String> engagementIds) {
		final var roles = rolesOf(engagementIds);
		final var contacts = contactReader.readOfEngagements(customer.getMunicipalityId(), engagementIds);
		return engagement -> toEngagement(engagement,
			roles.getOrDefault(engagement.getId(), List.of()),
			contacts.getOrDefault(engagement.getId(), Contacts.none()),
			customer.getProtectionLevel());
	}

	private Map<String, List<String>> rolesOf(final List<String> engagementIds) {
		if (engagementIds.isEmpty()) {
			return Map.of();
		}
		return engagementRoleRepository.findByIdEngagementIdInOrderByIdEngagementIdAscIdRoleAsc(engagementIds).stream()
			.collect(groupingBy(role -> role.getId().getEngagementId(), mapping(role -> role.getId().getRole(), toList())));
	}

	private CustomerEntity findCustomer(final String municipalityId, final String partyId) {
		return customerRepository.findByMunicipalityIdAndPartyId(municipalityId, partyId.toLowerCase(Locale.ROOT))
			.orElseThrow(() -> Problem.notFound(CUSTOMER_NOT_FOUND));
	}

	private EngagementEntity findEngagement(final CustomerEntity customer, final String engagementId) {
		return engagementRepository.findByIdAndCustomerId(engagementId.toLowerCase(Locale.ROOT), customer.getId())
			.orElseThrow(() -> Problem.notFound(ENGAGEMENT_NOT_FOUND));
	}
}
