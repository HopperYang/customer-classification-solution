package com.bank.rating.domain;

public record RuleHit(
        String ruleId,
        String ruleName,
        RuleType ruleType,
        int priority,
        boolean matched,
        int score,
        String riskLevelOverride,
        String description) {
}
