package com.bank.rating.domain;

import java.math.BigDecimal;
import java.util.List;

public record RatingResult(
        int totalScore,
        String riskLevel,
        BigDecimal transferLimit,
        boolean forcedByBlacklist,
        List<RuleHit> ruleHits,
        String ruleSetId,
        int ruleSetVersion) {
}
