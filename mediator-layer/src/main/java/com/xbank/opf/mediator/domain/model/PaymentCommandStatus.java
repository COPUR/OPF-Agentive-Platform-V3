package com.xbank.opf.mediator.domain.model;

public enum PaymentCommandStatus {
    ACCEPTED,
    DISPATCHED,
    COMPLETED,
    FAILED_DLQ
}
