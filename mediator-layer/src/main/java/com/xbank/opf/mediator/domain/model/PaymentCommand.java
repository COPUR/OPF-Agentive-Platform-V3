package com.xbank.opf.mediator.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;

public record PaymentCommand(
        String commandId,
        String idempotencyKey,
        String consentId,
        String debtorAccount,
        String creditorAccount,
        BigDecimal amount,
        String currency,
        PaymentCommandStatus status,
        Instant createdAt
) {
    public PaymentCommand {
        if (commandId == null || commandId.isBlank()) {
            throw new IllegalArgumentException("commandId is required");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("idempotencyKey is required");
        }
        if (consentId == null || consentId.isBlank()) {
            throw new IllegalArgumentException("consentId is required");
        }
        if (debtorAccount == null || debtorAccount.isBlank()) {
            throw new IllegalArgumentException("debtorAccount is required");
        }
        if (creditorAccount == null || creditorAccount.isBlank()) {
            throw new IllegalArgumentException("creditorAccount is required");
        }
        Objects.requireNonNull(amount, "amount is required");
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        if (currency == null || currency.trim().length() != 3) {
            throw new IllegalArgumentException("currency must be a 3-letter ISO code");
        }
        Objects.requireNonNull(status, "status is required");
        Objects.requireNonNull(createdAt, "createdAt is required");

        commandId = commandId.trim();
        idempotencyKey = idempotencyKey.trim();
        consentId = consentId.trim();
        debtorAccount = debtorAccount.trim();
        creditorAccount = creditorAccount.trim();
        currency = currency.trim().toUpperCase(Locale.ROOT);
    }

    public static PaymentCommand accept(
            String commandId,
            String idempotencyKey,
            String consentId,
            String debtorAccount,
            String creditorAccount,
            BigDecimal amount,
            String currency,
            Instant now
    ) {
        return new PaymentCommand(
                commandId,
                idempotencyKey,
                consentId,
                debtorAccount,
                creditorAccount,
                amount,
                currency,
                PaymentCommandStatus.ACCEPTED,
                now
        );
    }

    public PaymentCommand withStatus(PaymentCommandStatus nextStatus) {
        return new PaymentCommand(
                commandId,
                idempotencyKey,
                consentId,
                debtorAccount,
                creditorAccount,
                amount,
                currency,
                nextStatus,
                createdAt
        );
    }
}
