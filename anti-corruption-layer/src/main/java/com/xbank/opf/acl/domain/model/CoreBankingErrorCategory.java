package com.xbank.opf.acl.domain.model;

public enum CoreBankingErrorCategory {
    NONE(false),
    BUSINESS_VALIDATION(false),
    INSUFFICIENT_FUNDS(false),
    ACCOUNT_NOT_FOUND(false),
    CONSENT_OR_AUTH_REJECTED(false),
    TECHNICAL_TIMEOUT(true),
    TECHNICAL_CONNECTIVITY(true),
    TECHNICAL_PROTOCOL(true);

    private final boolean technical;

    CoreBankingErrorCategory(boolean technical) {
        this.technical = technical;
    }

    public boolean isTechnical() {
        return technical;
    }

    public boolean isBusiness() {
        return this != NONE && !technical;
    }
}
