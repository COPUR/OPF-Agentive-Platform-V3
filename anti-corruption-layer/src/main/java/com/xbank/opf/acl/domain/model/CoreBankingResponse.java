package com.xbank.opf.acl.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public record CoreBankingResponse(
        String correlationId,
        boolean success,
        String coreReferenceId,
        String statusCode,
        String statusMessage,
        CoreBankingErrorCategory errorCategory,
        boolean retryable,
        BigDecimal availableBalance,
        String currency,
        Instant processedAt
) {
    public CoreBankingResponse {
        if (correlationId == null || correlationId.isBlank()) {
            throw new IllegalArgumentException("correlationId is required");
        }
        if (statusCode == null || statusCode.isBlank()) {
            throw new IllegalArgumentException("statusCode is required");
        }
        Objects.requireNonNull(errorCategory, "errorCategory is required");
        Objects.requireNonNull(processedAt, "processedAt is required");
    }

    public static CoreBankingResponse success(
            String correlationId,
            String coreReferenceId,
            BigDecimal availableBalance,
            String currency,
            Instant processedAt
    ) {
        return new CoreBankingResponse(
                correlationId,
                true,
                coreReferenceId,
                "FIN-000",
                "SUCCESS",
                CoreBankingErrorCategory.NONE,
                false,
                availableBalance,
                currency,
                processedAt
        );
    }

    public static CoreBankingResponse businessError(
            String correlationId,
            String statusCode,
            String statusMessage,
            CoreBankingErrorCategory category,
            Instant processedAt
    ) {
        if (!category.isBusiness()) {
            throw new IllegalArgumentException("Expected business error category but got " + category);
        }
        return new CoreBankingResponse(
                correlationId,
                false,
                null,
                statusCode,
                statusMessage,
                category,
                false,
                null,
                null,
                processedAt
        );
    }

    public static CoreBankingResponse technicalError(
            String correlationId,
            String statusCode,
            String statusMessage,
            CoreBankingErrorCategory category,
            Instant processedAt
    ) {
        if (!category.isTechnical()) {
            throw new IllegalArgumentException("Expected technical error category but got " + category);
        }
        return new CoreBankingResponse(
                correlationId,
                false,
                null,
                statusCode,
                statusMessage,
                category,
                true,
                null,
                null,
                processedAt
        );
    }
}
