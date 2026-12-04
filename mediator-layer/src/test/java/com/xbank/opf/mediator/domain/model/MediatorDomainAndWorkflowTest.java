package com.xbank.opf.mediator.domain.model;

import com.xbank.opf.mediator.application.service.AgentWorkflowService;
import com.xbank.opf.mediator.infrastructure.adapter.in.kafka.AgentWorkflowOrchestrator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MediatorDomainAndWorkflowTest {

    @Test
    void outboxEventValidatesRequiredFieldsAndSupportsRetryAndDeadLetter() {
        Instant now = Instant.parse("2026-12-04T10:00:00Z");

        assertThrows(IllegalArgumentException.class, () -> OutboxEvent.pending(
                " ", "agg-1", "PaymentCommand", "PaymentAccepted", "opf.payments", "key-1", "{}", 3, now));
        assertThrows(IllegalArgumentException.class, () -> OutboxEvent.pending(
                "evt-1", " ", "PaymentCommand", "PaymentAccepted", "opf.payments", "key-1", "{}", 3, now));
        assertThrows(IllegalArgumentException.class, () -> OutboxEvent.pending(
                "evt-1", "agg-1", " ", "PaymentAccepted", "opf.payments", "key-1", "{}", 3, now));
        assertThrows(IllegalArgumentException.class, () -> OutboxEvent.pending(
                "evt-1", "agg-1", "PaymentCommand", " ", "opf.payments", "key-1", "{}", 3, now));
        assertThrows(IllegalArgumentException.class, () -> OutboxEvent.pending(
                "evt-1", "agg-1", "PaymentCommand", "PaymentAccepted", " ", "key-1", "{}", 3, now));
        assertThrows(IllegalArgumentException.class, () -> OutboxEvent.pending(
                "evt-1", "agg-1", "PaymentCommand", "PaymentAccepted", "opf.payments", " ", "{}", 3, now));
        assertThrows(IllegalArgumentException.class, () -> OutboxEvent.pending(
                "evt-1", "agg-1", "PaymentCommand", "PaymentAccepted", "opf.payments", "key-1", " ", 3, now));
        assertThrows(IllegalArgumentException.class, () -> OutboxEvent.pending(
                "evt-1", "agg-1", "PaymentCommand", "PaymentAccepted", "opf.payments", "key-1", "{}", 0, now));
        assertThrows(IllegalArgumentException.class, () -> new OutboxEvent(
                "evt-1", "agg-1", "PaymentCommand", "PaymentAccepted", "opf.payments", "key-1", "{}",
                OutboxEventStatus.PENDING, -1, 3, null, now, now, null));

        OutboxEvent pending = OutboxEvent.pending(
                "evt-1", "agg-1", "PaymentCommand", "PaymentAccepted", "opf.payments", "key-1", "{}", 2, now);
        assertTrue(pending.isDue(now));
        assertFalse(pending.isDue(now.minusSeconds(1)));

        OutboxEvent failedOnce = pending.recordFailure(" ", now.plusSeconds(1), Duration.ofSeconds(5));
        assertEquals(OutboxEventStatus.PENDING, failedOnce.status());
        assertEquals("Unknown publish error", failedOnce.lastError());
        assertEquals(1, failedOnce.attemptCount());

        OutboxEvent deadLettered = failedOnce.recordFailure("broker down", now.plusSeconds(10), Duration.ofSeconds(5));
        assertEquals(OutboxEventStatus.DEAD_LETTERED, deadLettered.status());
        assertEquals("broker down", deadLettered.lastError());
        assertFalse(deadLettered.isDue(now.plusSeconds(100)));

        OutboxEvent published = pending.markPublished(now.plusSeconds(2));
        assertEquals(OutboxEventStatus.PUBLISHED, published.status());
        assertEquals(1, published.attemptCount());
        assertNotNull(published.publishedAt());
    }

    @Test
    void paymentCommandValidatesFieldsNormalizesCurrencyAndUpdatesStatus() {
        Instant now = Instant.parse("2026-12-04T10:00:00Z");

        assertThrows(IllegalArgumentException.class, () -> PaymentCommand.accept(
                " ", "idem-1", "cons-1", "DEBT-1", "CRED-1", BigDecimal.TEN, "AED", now));
        assertThrows(IllegalArgumentException.class, () -> PaymentCommand.accept(
                "cmd-1", " ", "cons-1", "DEBT-1", "CRED-1", BigDecimal.TEN, "AED", now));
        assertThrows(IllegalArgumentException.class, () -> PaymentCommand.accept(
                "cmd-1", "idem-1", " ", "DEBT-1", "CRED-1", BigDecimal.TEN, "AED", now));
        assertThrows(IllegalArgumentException.class, () -> PaymentCommand.accept(
                "cmd-1", "idem-1", "cons-1", " ", "CRED-1", BigDecimal.TEN, "AED", now));
        assertThrows(IllegalArgumentException.class, () -> PaymentCommand.accept(
                "cmd-1", "idem-1", "cons-1", "DEBT-1", " ", BigDecimal.TEN, "AED", now));
        assertThrows(IllegalArgumentException.class, () -> PaymentCommand.accept(
                "cmd-1", "idem-1", "cons-1", "DEBT-1", "CRED-1", BigDecimal.ZERO, "AED", now));
        assertThrows(IllegalArgumentException.class, () -> PaymentCommand.accept(
                "cmd-1", "idem-1", "cons-1", "DEBT-1", "CRED-1", BigDecimal.TEN, "AE", now));

        PaymentCommand cmd = PaymentCommand.accept(
                " cmd-1 ", " idem-1 ", " cons-1 ", " DEBT-1 ", " CRED-1 ", BigDecimal.valueOf(250), " aed ", now);
        assertEquals("cmd-1", cmd.commandId());
        assertEquals("AED", cmd.currency());
        assertEquals(PaymentCommandStatus.ACCEPTED, cmd.status());

        PaymentCommand dispatched = cmd.withStatus(PaymentCommandStatus.DISPATCHED);
        assertEquals(PaymentCommandStatus.DISPATCHED, dispatched.status());
    }

    @Test
    void agentWorkflowServiceAndOrchestratorInitiateWorkflow() {
        AgentWorkflowService service = new AgentWorkflowService();
        String result = service.executeIntentWorkflow("DOMESTIC_PAYMENT");
        assertTrue(result.startsWith("AGENT_WORKFLOW_INITIATED_"));

        List<String> capturedIntents = new ArrayList<>();
        AgentWorkflowService recordingService = new AgentWorkflowService() {
            @Override
            public String executeIntentWorkflow(String intentType) {
                capturedIntents.add(intentType);
                return super.executeIntentWorkflow(intentType);
            }
        };
        AgentWorkflowOrchestrator orchestrator = new AgentWorkflowOrchestrator(recordingService);
        orchestrator.onWorkflowEvent("SALARY_BATCH");
        assertEquals(List.of("SALARY_BATCH"), capturedIntents);
    }
}
