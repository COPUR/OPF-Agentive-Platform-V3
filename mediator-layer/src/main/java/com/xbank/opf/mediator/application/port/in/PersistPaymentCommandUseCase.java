package com.xbank.opf.mediator.application.port.in;

import com.xbank.opf.mediator.domain.model.OutboxEvent;
import com.xbank.opf.mediator.domain.model.PaymentCommand;

public interface PersistPaymentCommandUseCase {

    PaymentCommandResult persist(PaymentCommand command);

    OutboxRelaySummary relayPendingOutboxEvents(int batchSize);

    record PaymentCommandResult(PaymentCommand command, OutboxEvent outboxEvent, boolean duplicate) {
    }

    record OutboxRelaySummary(int publishedCount, int retriedCount, int deadLetteredCount) {
    }
}
