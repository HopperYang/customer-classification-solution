package com.bank.rating.domain;

public record RiskLevelConfig(
        String riskLevel,
        String displayName,
        String displayNameEnglish,
        String description,
        long dailyNonCounterLimit,
        long singleTransactionLimit,
        long dailyTransferLimit,
        int sortOrder,
        boolean regulatoryLocked) {
}
