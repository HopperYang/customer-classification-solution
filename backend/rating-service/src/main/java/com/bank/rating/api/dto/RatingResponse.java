package com.bank.rating.api.dto;

import com.bank.rating.domain.RatingResult;
import com.bank.rating.domain.RuleHit;

import java.math.BigDecimal;
import java.util.List;

public record RatingResponse(
        String requestId,
        String customerId,
        String customerType,
        int totalScore,
        String riskLevel,
        BigDecimal transferLimit,
        boolean forcedByBlacklist,
        String ruleSetVersion,
        String cepRecordId,
        List<RuleHitDto> ruleHits) {

    public static RatingResponse from(RatingRequest request, RatingResult result, String cepRecordId) {
        return new RatingResponse(
                request.requestId(),
                request.customerId(),
                request.customerType(),
                result.totalScore(),
                result.riskLevel(),
                result.transferLimit(),
                result.forcedByBlacklist(),
                String.valueOf(result.ruleSetVersion()),
                cepRecordId,
                result.ruleHits().stream().map(RuleHitDto::from).toList());
    }
}
