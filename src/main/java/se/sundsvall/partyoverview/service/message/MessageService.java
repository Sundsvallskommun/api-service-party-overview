package se.sundsvall.partyoverview.service.message;

import generated.se.sundsvall.partyoverview.ObjectMessage;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import se.sundsvall.dept44.requestid.RequestId;
import se.sundsvall.partyoverview.integration.db.PartyRoleRepository;
import se.sundsvall.partyoverview.integration.db.model.PartyRoleEntity;
import se.sundsvall.partyoverview.integration.db.transaction.DeadlockRetry;
import se.sundsvall.partyoverview.service.mapper.ObjectChangeMapper;
import se.sundsvall.partyoverview.service.message.PartyClassifier.ClassifiedParties;
import se.sundsvall.partyoverview.service.model.ObjectChange;
import se.sundsvall.partyoverview.service.util.LogValueUtil;

import static java.util.Objects.requireNonNullElse;
import static se.sundsvall.partyoverview.integration.db.model.Operation.DELETE;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.UNCLASSIFIED;

/**
 * Applies the messages about errands, assets, contracts and customers.
 * <p>
 * The message is validated, and its parties are looked up in Citizen and LegalEntity outside any transaction, so that
 * a slow integration holds no locks in the database. {@link MessageWriter} then writes the message in a transaction
 * that {@link DeadlockRetry} runs again on a deadlock, a lock timeout or a duplicate key.
 * <ul>
 * <li>{@link LegalIdMapper} maps the parties' legalIds to partyIds.</li>
 * <li>A role that the source has not classified is saved as {@code UNCLASSIFIED} in a transaction of its own.</li>
 * <li>{@link MessagePartyLookup} looks up the new customers, the contact persons' protection and the population
 * register's status of the persons they point at.</li>
 * </ul>
 * Nothing that Citizen or LegalEntity answers is logged, and no log line has a legalId or a partyId.
 * <p>
 * The only party of a {@code CUSTOMER} message is the customer whatever its roles, so the source's roles are neither
 * read nor saved. The message is ignored, with a WARN that gives the source and the message's id, when the party has
 * neither a partyId nor a legalId that can be mapped. A {@code DELETE} needs no other lookup.
 */
@Service
@Validated
public class MessageService {

	private static final Logger LOG = LoggerFactory.getLogger(MessageService.class);

	private final PartyRoleRepository partyRoleRepository;
	private final LegalIdMapper legalIdMapper;
	private final MessagePartyLookup messagePartyLookup;
	private final DeadlockRetry deadlockRetry;
	private final MessageWriter messageWriter;

	MessageService(final PartyRoleRepository partyRoleRepository, final LegalIdMapper legalIdMapper, final MessagePartyLookup messagePartyLookup,
		final DeadlockRetry deadlockRetry, final MessageWriter messageWriter) {
		this.partyRoleRepository = partyRoleRepository;
		this.legalIdMapper = legalIdMapper;
		this.messagePartyLookup = messagePartyLookup;
		this.deadlockRetry = deadlockRetry;
		this.messageWriter = messageWriter;
	}

	/**
	 * Applies a message about an errand, an asset, a contract or a customer. Must not be called in a transaction.
	 *
	 * @param  source                   the source, from the message's {@code cloudEvents:source}
	 * @param  messageId                the message's {@code message-id}
	 * @param  message                  the message, which is validated
	 * @throws IllegalArgumentException if the message is about a contact setting
	 */
	public void handle(final String source, final String messageId, @Valid final ObjectMessage message) {
		final var change = ObjectChangeMapper.toObjectChange(source, messageId, RequestId.get(), message);
		final var prepared = switch (change.objectType()) {
			case ERRAND, ASSET, CONTRACT -> Optional.of(change.operation() == DELETE ? PreparedMessage.withoutParties(change) : prepareObject(change));
			case CUSTOMER -> prepareCustomer(change);
			case CONTACT_SETTING -> throw new IllegalArgumentException("MessageService applies errands, assets, contracts and customers, not " + change.objectType());
		};
		prepared.ifPresent(preparedMessage -> deadlockRetry.execute(() -> {
			messageWriter.apply(preparedMessage);
			return null;
		}));
	}

	/**
	 * Prepares a {@code CUSTOMER} message, whose only party is the customer whatever its roles. The source's roles are
	 * not read, and no role is saved.
	 *
	 * @return the message, or empty when it is ignored, since its party has neither a partyId nor a legalId that can be
	 *         mapped
	 */
	private Optional<PreparedMessage> prepareCustomer(final ObjectChange change) {
		final var customer = legalIdMapper.mapCustomer(change);
		if (customer.isEmpty()) {
			LOG.warn("The CUSTOMER message {} from {} is ignored, since its party has neither a partyId nor a legalId that can be mapped", change.messageId(),
				change.source());
			return Optional.empty();
		}
		if (change.operation() == DELETE) {
			return Optional.of(PreparedMessage.customerDelete(change, customer.get()));
		}
		return Optional.of(messagePartyLookup.prepare(change, new ClassifiedParties(List.of(customer.get()), List.of(), Set.of())));
	}

	private PreparedMessage prepareObject(final ObjectChange change) {
		final var roleRows = partyRoleRepository.findByMunicipalityIdAndSource(change.municipalityId(), change.source());
		final var classifier = new PartyClassifier(change.namespace(), RoleClassifications.of(roleRows));
		final var classified = classifier.classify(legalIdMapper.mapParties(change, classifier));
		saveMissingRoles(change, classifier.missingRoles(change.parties()));
		return messagePartyLookup.prepare(change, classified);
	}

	private void saveMissingRoles(final ObjectChange change, final List<String> missingRoles) {
		if (missingRoles.isEmpty()) {
			return;
		}
		missingRoles.stream()
			.map(LogValueUtil::loggable)
			.forEach(role -> LOG.warn("{} has no classification of the role '{}' in party_role", change.source(), role));
		final var namespaceKey = requireNonNullElse(change.namespace(), "");
		deadlockRetry.execute(() -> {
			missingRoles.stream()
				.filter(role -> !partyRoleRepository.existsByKey(change.municipalityId(), change.source(), namespaceKey, role))
				.forEach(role -> partyRoleRepository.saveAndFlush(PartyRoleEntity.create()
					.withMunicipalityId(change.municipalityId())
					.withSource(change.source())
					.withNamespace(change.namespace())
					.withRole(role)
					.withClassification(UNCLASSIFIED)));
			return null;
		});
	}
}
