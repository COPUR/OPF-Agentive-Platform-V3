package com.xbank.opf.acl.domain.model;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Objects;

public record CoreBankingRequest(
        String correlationId,
        String consentId,
        CoreBankingOperation operation,
        String accountId,
        String counterpartyAccountId,
        BigDecimal amount,
        String currency
) {
    public CoreBankingRequest {
        if (correlationId == null || correlationId.isBlank()) {
            throw new IllegalArgumentException("correlationId is required");
        }
        if (consentId == null || consentId.isBlank()) {
            throw new IllegalArgumentException("consentId is required");
        }
        Objects.requireNonNull(operation, "operation is required");
        if (accountId == null || accountId.isBlank()) {
            throw new IllegalArgumentException("accountId is required");
        }
        correlationId = correlationId.trim();
        consentId = consentId.trim();
        accountId = accountId.trim();
        counterpartyAccountId = counterpartyAccountId == null ? null : counterpartyAccountId.trim();
        currency = currency == null ? null : currency.trim().toUpperCase(Locale.ROOT);

        if (operation == CoreBankingOperation.DOMESTIC_PAYMENT) {
            if (counterpartyAccountId == null || counterpartyAccountId.isBlank()) {
                throw new IllegalArgumentException("counterpartyAccountId is required for DOMESTIC_PAYMENT");
            }
            if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("positive amount is required for DOMESTIC_PAYMENT");
            }
            if (currency == null || currency.length() != 3) {
                throw new IllegalArgumentException("3-letter currency is required for DOMESTIC_PAYMENT");
            }
        }
    }

    public static CoreBankingRequest accountInquiry(String correlationId, String consentId, String accountId) {
        return new CoreBankingRequest(
                correlationId,
                consentId,
                CoreBankingOperation.ACCOUNT_INQUIRY,
                accountId,
                null,
                null,
                null
        );
    }

    public static CoreBankingRequest balanceInquiry(String correlationId, String consentId, String accountId) {
        return new CoreBankingRequest(
                correlationId,
                consentId,
                CoreBankingOperation.BALANCE_INQUIRY,
                accountId,
                null,
                null,
                null
        );
    }

    public static CoreBankingRequest domesticPayment(
            String correlationId,
            String consentId,
            String debtorAccountId,
            String creditorAccountId,
            BigDecimal amount,
            String currency
    ) {
        return new CoreBankingRequest(
                correlationId,
                consentId,
                CoreBankingOperation.DOMESTIC_PAYMENT,
                debtorAccountId,
                creditorAccountId,
                amount,
                currency
        );
    }
}
