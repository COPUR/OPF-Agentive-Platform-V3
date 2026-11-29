package com.xbank.opf.mediator.domain.model;

public enum OutboxEventStatus {
    PENDING,
    PUBLISHED,
    DEAD_LETTERED
}
