package com.bank.rating.domain;

public record RiskLevelConfig(
        String riskLevel,
        String displayName,
        String description,
        long dailyNonCounterLimit,
        long singleTransactionLimit,
        int sortOrder,
        boolean regulatoryLocked) {
}
