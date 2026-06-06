package com.bank.rating.api.dto;

import com.bank.rating.domain.RuleHit;

public record RuleHitDto(
        String ruleId,
        String ruleName,
        String ruleType,
        int priority,
        boolean matched,
        int score,
        String riskLevelOverride,
        String description) {

    public static RuleHitDto from(RuleHit hit) {
        return new RuleHitDto(
                hit.ruleId(),
                hit.ruleName(),
                hit.ruleType().name(),
                hit.priority(),
                hit.matched(),
                hit.score(),
                hit.riskLevelOverride(),
                hit.description());
    }
}
