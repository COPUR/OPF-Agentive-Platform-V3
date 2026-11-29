package com.xbank.opf.acl.domain.model;

public enum CoreBankingOperation {
    ACCOUNT_INQUIRY("AcctInq"),
    BALANCE_INQUIRY("BalInq"),
    DOMESTIC_PAYMENT("XferTrnAdd");

    private final String finacleServiceId;

    CoreBankingOperation(String finacleServiceId) {
        this.finacleServiceId = finacleServiceId;
    }

    public String finacleServiceId() {
        return finacleServiceId;
    }
}
