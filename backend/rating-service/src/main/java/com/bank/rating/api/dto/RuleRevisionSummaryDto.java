package com.bank.rating.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record RuleRevisionSummaryDto(
        String id,
        String ruleId,
        int revisionNumber,
        Instant changedAt,
        String changedBy,
        int changeCount,
        String summary) {
}
