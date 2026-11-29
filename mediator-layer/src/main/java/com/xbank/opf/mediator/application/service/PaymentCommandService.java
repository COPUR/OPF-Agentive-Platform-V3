package com.xbank.opf.mediator.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xbank.opf.mediator.application.port.in.PersistPaymentCommandUseCase;
import com.xbank.opf.mediator.domain.model.OutboxEvent;
import com.xbank.opf.mediator.domain.model.OutboxEventStatus;
import com.xbank.opf.mediator.domain.model.PaymentCommand;
import com.xbank.opf.mediator.domain.model.PaymentCommandStatus;
import com.xbank.opf.mediator.domain.port.out.OutboxEventRepositoryPort;
import com.xbank.opf.mediator.domain.port.out.OutboxPublisherPort;
import com.xbank.opf.mediator.domain.port.out.PaymentCommandRepositoryPort;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Hexagonal application service implementing transactional outbox persistence,
 * idempotency deduplication, exponential-backoff retries, and DLQ routing.
 */
@Service
public class PaymentCommandService implements PersistPaymentCommandUseCase {

    public static final String PAYMENT_COMMANDS_TOPIC = "opf.pisp.payment-commands";
    public static final String AGGREGATE_TYPE = "PaymentCommand";
    public static final String EVENT_TYPE_ACCEPTED = "PaymentCommandAccepted";
    private static final int DEFAULT_MAX_RETRIES = 3;
    private static final Duration DEFAULT_RETRY_BACKOFF = Duration.ofSeconds(5);

    private final PaymentCommandRepositoryPort paymentCommandRepository;
    private final OutboxEventRepositoryPort outboxEventRepository;
    private final OutboxPublisherPort outboxPublisher;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final int maxRetries;
    private final Duration retryBackoff;

    @Autowired
    public PaymentCommandService(
            PaymentCommandRepositoryPort paymentCommandRepository,
            OutboxEventRepositoryPort outboxEventRepository,
            OutboxPublisherPort outboxPublisher
    ) {
        this(
                paymentCommandRepository,
                outboxEventRepository,
                outboxPublisher,
                new ObjectMapper(),
                Clock.systemUTC(),
                DEFAULT_MAX_RETRIES,
                DEFAULT_RETRY_BACKOFF
        );
    }

    public PaymentCommandService(
            PaymentCommandRepositoryPort paymentCommandRepository,
            OutboxEventRepositoryPort outboxEventRepository,
            OutboxPublisherPort outboxPublisher,
            ObjectMapper objectMapper,
            Clock clock,
            int maxRetries,
            Duration retryBackoff
    ) {
        this.paymentCommandRepository = Objects.requireNonNull(paymentCommandRepository, "paymentCommandRepository is required");
        this.outboxEventRepository = Objects.requireNonNull(outboxEventRepository, "outboxEventRepository is required");
        this.outboxPublisher = Objects.requireNonNull(outboxPublisher, "outboxPublisher is required");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper is required");
        this.clock = Objects.requireNonNull(clock, "clock is required");
        if (maxRetries <= 0) {
            throw new IllegalArgumentException("maxRetries must be positive");
        }
        this.maxRetries = maxRetries;
        this.retryBackoff = Objects.requireNonNull(retryBackoff, "retryBackoff is required");
    }

    @Override
    @Transactional
    public PaymentCommandResult persist(PaymentCommand command) {
        Objects.requireNonNull(command, "command is required");

        Optional<PaymentCommand> existing = paymentCommandRepository.findByIdempotencyKey(command.idempotencyKey());
        if (existing.isPresent()) {
            PaymentCommand existingCommand = existing.get();
            OutboxEvent existingOutbox = outboxEventRepository.findByAggregateId(existingCommand.commandId())
                    .orElse(null);
            return new PaymentCommandResult(existingCommand, existingOutbox, true);
        }

        PaymentCommand savedCommand = paymentCommandRepository.save(command);
        Instant now = clock.instant();
        OutboxEvent outboxEvent = OutboxEvent.pending(
                "evt-" + UUID.randomUUID(),
                savedCommand.commandId(),
                AGGREGATE_TYPE,
                EVENT_TYPE_ACCEPTED,
                PAYMENT_COMMANDS_TOPIC,
                savedCommand.consentId(),
                serializeCommandPayload(savedCommand),
                maxRetries,
                now
        );
        OutboxEvent savedOutbox = outboxEventRepository.save(outboxEvent);
        return new PaymentCommandResult(savedCommand, savedOutbox, false);
    }

    @Override
    public OutboxRelaySummary relayPendingOutboxEvents(int batchSize) {
        if (batchSize <= 0) {
            throw new IllegalArgumentException("batchSize must be positive");
        }
        Instant now = clock.instant();
        List<OutboxEvent> dueEvents = outboxEventRepository.findPendingDue(now, batchSize);
        int published = 0;
        int retried = 0;
        int deadLettered = 0;

        for (OutboxEvent event : dueEvents) {
            try {
                outboxPublisher.publish(event);
                OutboxEvent publishedEvent = event.markPublished(now);
                outboxEventRepository.save(publishedEvent);
                updateCommandStatus(event.aggregateId(), PaymentCommandStatus.DISPATCHED);
                published++;
            } catch (RuntimeException ex) {
                String errorReason = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
                OutboxEvent failedEvent = event.recordFailure(errorReason, now, retryBackoff);
                outboxEventRepository.save(failedEvent);
                if (failedEvent.status() == OutboxEventStatus.DEAD_LETTERED) {
                    outboxPublisher.publishToDlq(failedEvent, errorReason);
                    updateCommandStatus(event.aggregateId(), PaymentCommandStatus.FAILED_DLQ);
                    deadLettered++;
                } else {
                    retried++;
                }
            }
        }
        return new OutboxRelaySummary(published, retried, deadLettered);
    }

    private void updateCommandStatus(String commandId, PaymentCommandStatus status) {
        paymentCommandRepository.findById(commandId)
                .map(cmd -> cmd.withStatus(status))
                .ifPresent(paymentCommandRepository::save);
    }

    private String serializeCommandPayload(PaymentCommand command) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("commandId", command.commandId());
        payload.put("idempotencyKey", command.idempotencyKey());
        payload.put("consentId", command.consentId());
        payload.put("debtorAccount", command.debtorAccount());
        payload.put("creditorAccount", command.creditorAccount());
        payload.put("amount", command.amount().toPlainString());
        payload.put("currency", command.currency());
        payload.put("status", command.status().name());
        payload.put("createdAt", command.createdAt().toString());
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize PaymentCommand outbox payload", ex);
        }
    }
}
