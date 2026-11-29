package com.xbank.opf.mediator.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xbank.opf.mediator.application.port.in.PersistPaymentCommandUseCase.OutboxRelaySummary;
import com.xbank.opf.mediator.application.port.in.PersistPaymentCommandUseCase.PaymentCommandResult;
import com.xbank.opf.mediator.domain.model.OutboxEvent;
import com.xbank.opf.mediator.domain.model.OutboxEventStatus;
import com.xbank.opf.mediator.domain.model.PaymentCommand;
import com.xbank.opf.mediator.domain.model.PaymentCommandStatus;
import com.xbank.opf.mediator.domain.port.out.OutboxPublisherPort;
import com.xbank.opf.mediator.infrastructure.adapter.out.persistence.InMemoryOutboxEventRepository;
import com.xbank.opf.mediator.infrastructure.adapter.out.persistence.InMemoryPaymentCommandRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PaymentCommandServiceTest {

    private static final Instant T0 = Instant.parse("2026-11-29T12:00:00Z");

    private InMemoryPaymentCommandRepository commandRepo;
    private InMemoryOutboxEventRepository outboxRepo;
    private OutboxPublisherPort publisher;
    private AtomicReference<Instant> currentInstant;
    private PaymentCommandService service;

    @BeforeEach
    void setUp() {
        commandRepo = new InMemoryPaymentCommandRepository();
        outboxRepo = new InMemoryOutboxEventRepository();
        publisher = mock(OutboxPublisherPort.class);
        currentInstant = new AtomicReference<>(T0);
        Clock mutableClock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return currentInstant.get();
            }
        };
        service = new PaymentCommandService(
                commandRepo,
                outboxRepo,
                publisher,
                new ObjectMapper(),
                mutableClock,
                3,
                Duration.ofSeconds(10)
        );
    }

    @Test
    void persistsPaymentCommandAndPendingOutboxEventAtomically() {
        PaymentCommand cmd = sampleCommand("cmd-1", "idem-001");

        PaymentCommandResult result = service.persist(cmd);

        assertThat(result.duplicate()).isFalse();
        assertThat(result.command().status()).isEqualTo(PaymentCommandStatus.ACCEPTED);
        assertThat(result.outboxEvent()).isNotNull();
        assertThat(result.outboxEvent().status()).isEqualTo(OutboxEventStatus.PENDING);
        assertThat(result.outboxEvent().aggregateId()).isEqualTo("cmd-1");
        assertThat(result.outboxEvent().topic()).isEqualTo(PaymentCommandService.PAYMENT_COMMANDS_TOPIC);
        assertThat(result.outboxEvent().payload()).contains("idem-001").contains("1250.50");
        assertThat(commandRepo.findById("cmd-1")).isPresent();
        assertThat(outboxRepo.findByAggregateId("cmd-1")).isPresent();
    }

    @Test
    void deduplicatesRepeatedPaymentCommandWithSameIdempotencyKey() {
        PaymentCommand first = sampleCommand("cmd-1", "idem-dup");
        PaymentCommand duplicateAttempt = sampleCommand("cmd-2", "idem-dup");

        PaymentCommandResult firstResult = service.persist(first);
        PaymentCommandResult secondResult = service.persist(duplicateAttempt);

        assertThat(firstResult.duplicate()).isFalse();
        assertThat(secondResult.duplicate()).isTrue();
        assertThat(secondResult.command().commandId()).isEqualTo("cmd-1");
        assertThat(secondResult.outboxEvent().eventId()).isEqualTo(firstResult.outboxEvent().eventId());
        assertThat(commandRepo.findById("cmd-2")).isEmpty();
    }

    @Test
    void relaysPendingOutboxEventAndMarksCommandDispatched() {
        PaymentCommandResult persisted = service.persist(sampleCommand("cmd-relay-1", "idem-relay-1"));
        doNothing().when(publisher).publish(any(OutboxEvent.class));

        OutboxRelaySummary summary = service.relayPendingOutboxEvents(10);

        assertThat(summary.publishedCount()).isEqualTo(1);
        assertThat(summary.retriedCount()).isEqualTo(0);
        assertThat(summary.deadLetteredCount()).isEqualTo(0);

        OutboxEvent updatedOutbox = outboxRepo.findById(persisted.outboxEvent().eventId()).orElseThrow();
        assertThat(updatedOutbox.status()).isEqualTo(OutboxEventStatus.PUBLISHED);
        assertThat(updatedOutbox.attemptCount()).isEqualTo(1);
        assertThat(updatedOutbox.publishedAt()).isEqualTo(T0);

        PaymentCommand updatedCommand = commandRepo.findById("cmd-relay-1").orElseThrow();
        assertThat(updatedCommand.status()).isEqualTo(PaymentCommandStatus.DISPATCHED);
        verify(publisher, times(1)).publish(any(OutboxEvent.class));
        verify(publisher, never()).publishToDlq(any(), any());
    }

    @Test
    void retriesWithExponentialBackoffAndRoutesToDlqAfterMaxRetriesExhausted() {
        PaymentCommandResult persisted = service.persist(sampleCommand("cmd-dlq-1", "idem-dlq-1"));
        doThrow(new RuntimeException("Kafka broker unavailable")).when(publisher).publish(any(OutboxEvent.class));

        // Attempt 1 at T0 -> fails, scheduled for retry at T0 + 10s
        OutboxRelaySummary attempt1 = service.relayPendingOutboxEvents(10);
        assertThat(attempt1.retriedCount()).isEqualTo(1);
        assertThat(attempt1.deadLetteredCount()).isEqualTo(0);

        // Immediately at T0 + 5s -> not due yet (respects backoff)
        currentInstant.set(T0.plusSeconds(5));
        OutboxRelaySummary skipped = service.relayPendingOutboxEvents(10);
        assertThat(skipped.publishedCount()).isZero();
        assertThat(skipped.retriedCount()).isZero();
        assertThat(skipped.deadLetteredCount()).isZero();

        // Attempt 2 at T0 + 10s -> fails, scheduled for retry at T0 + 30s (20s exponential backoff)
        currentInstant.set(T0.plusSeconds(10));
        OutboxRelaySummary attempt2 = service.relayPendingOutboxEvents(10);
        assertThat(attempt2.retriedCount()).isEqualTo(1);
        verify(publisher, never()).publishToDlq(any(), any());

        // Attempt 3 at T0 + 30s -> reaches maxRetries=3 -> dead-lettered to DLQ
        currentInstant.set(T0.plusSeconds(30));
        OutboxRelaySummary attempt3 = service.relayPendingOutboxEvents(10);
        assertThat(attempt3.deadLetteredCount()).isEqualTo(1);

        OutboxEvent dlqEvent = outboxRepo.findById(persisted.outboxEvent().eventId()).orElseThrow();
        assertThat(dlqEvent.status()).isEqualTo(OutboxEventStatus.DEAD_LETTERED);
        assertThat(dlqEvent.attemptCount()).isEqualTo(3);
        assertThat(dlqEvent.lastError()).contains("Kafka broker unavailable");

        PaymentCommand failedCommand = commandRepo.findById("cmd-dlq-1").orElseThrow();
        assertThat(failedCommand.status()).isEqualTo(PaymentCommandStatus.FAILED_DLQ);
        verify(publisher, times(1)).publishToDlq(eq(dlqEvent), eq("Kafka broker unavailable"));
    }

    @Test
    void enforcesPaymentCommandDomainInvariants() {
        assertThatThrownBy(() -> PaymentCommand.accept(
                "cmd-bad", "idem-1", "consent-1", "ACC-1", "ACC-2", BigDecimal.ZERO, "AED", T0
        )).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("positive");

        assertThatThrownBy(() -> PaymentCommand.accept(
                "cmd-bad", " ", "consent-1", "ACC-1", "ACC-2", new BigDecimal("10.00"), "AED", T0
        )).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("idempotencyKey");

        assertThatThrownBy(() -> PaymentCommand.accept(
                "cmd-bad", "idem-1", "consent-1", "ACC-1", "ACC-2", new BigDecimal("10.00"), "DIRHAM", T0
        )).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("3-letter");
    }

    private PaymentCommand sampleCommand(String commandId, String idempotencyKey) {
        return PaymentCommand.accept(
                commandId,
                idempotencyKey,
                "consent-9001",
                "AE070331234567890123456",
                "AE550260001015345678901",
                new BigDecimal("1250.50"),
                "AED",
                T0
        );
    }
}
