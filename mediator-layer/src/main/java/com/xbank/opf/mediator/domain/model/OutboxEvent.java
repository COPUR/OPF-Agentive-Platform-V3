package com.xbank.opf.mediator.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

public record OutboxEvent(
        String eventId,
        String aggregateId,
        String aggregateType,
        String eventType,
        String topic,
        String partitionKey,
        String payload,
        OutboxEventStatus status,
        int attemptCount,
        int maxRetries,
        String lastError,
        Instant createdAt,
        Instant nextAttemptAt,
        Instant publishedAt
) {
    public OutboxEvent {
        if (eventId == null || eventId.isBlank()) {
            throw new IllegalArgumentException("eventId is required");
        }
        if (aggregateId == null || aggregateId.isBlank()) {
            throw new IllegalArgumentException("aggregateId is required");
        }
        if (aggregateType == null || aggregateType.isBlank()) {
            throw new IllegalArgumentException("aggregateType is required");
        }
        if (eventType == null || eventType.isBlank()) {
            throw new IllegalArgumentException("eventType is required");
        }
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("topic is required");
        }
        if (partitionKey == null || partitionKey.isBlank()) {
            throw new IllegalArgumentException("partitionKey is required");
        }
        if (payload == null || payload.isBlank()) {
            throw new IllegalArgumentException("payload is required");
        }
        Objects.requireNonNull(status, "status is required");
        if (attemptCount < 0) {
            throw new IllegalArgumentException("attemptCount cannot be negative");
        }
        if (maxRetries <= 0) {
            throw new IllegalArgumentException("maxRetries must be positive");
        }
        Objects.requireNonNull(createdAt, "createdAt is required");
        Objects.requireNonNull(nextAttemptAt, "nextAttemptAt is required");
    }

    public static OutboxEvent pending(
            String eventId,
            String aggregateId,
            String aggregateType,
            String eventType,
            String topic,
            String partitionKey,
            String payload,
            int maxRetries,
            Instant now
    ) {
        return new OutboxEvent(
                eventId,
                aggregateId,
                aggregateType,
                eventType,
                topic,
                partitionKey,
                payload,
                OutboxEventStatus.PENDING,
                0,
                maxRetries,
                null,
                now,
                now,
                null
        );
    }

    public boolean isDue(Instant now) {
        return status == OutboxEventStatus.PENDING && !nextAttemptAt.isAfter(now);
    }

    public OutboxEvent markPublished(Instant now) {
        Objects.requireNonNull(now, "published timestamp is required");
        return new OutboxEvent(
                eventId,
                aggregateId,
                aggregateType,
                eventType,
                topic,
                partitionKey,
                payload,
                OutboxEventStatus.PUBLISHED,
                attemptCount + 1,
                maxRetries,
                null,
                createdAt,
                nextAttemptAt,
                now
        );
    }

    public OutboxEvent recordFailure(String errorMessage, Instant now, Duration baseBackoff) {
        Objects.requireNonNull(now, "failure timestamp is required");
        Objects.requireNonNull(baseBackoff, "baseBackoff is required");
        int nextAttempts = attemptCount + 1;
        String safeError = (errorMessage == null || errorMessage.isBlank()) ? "Unknown publish error" : errorMessage;
        if (nextAttempts >= maxRetries) {
            return new OutboxEvent(
                    eventId,
                    aggregateId,
                    aggregateType,
                    eventType,
                    topic,
                    partitionKey,
                    payload,
                    OutboxEventStatus.DEAD_LETTERED,
                    nextAttempts,
                    maxRetries,
                    safeError,
                    createdAt,
                    now,
                    null
            );
        }
        long multiplier = 1L << Math.min(nextAttempts - 1, 10);
        Instant retryAt = now.plus(baseBackoff.multipliedBy(multiplier));
        return new OutboxEvent(
                eventId,
                aggregateId,
                aggregateType,
                eventType,
                topic,
                partitionKey,
                payload,
                OutboxEventStatus.PENDING,
                nextAttempts,
                maxRetries,
                safeError,
                createdAt,
                retryAt,
                null
        );
    }
}
