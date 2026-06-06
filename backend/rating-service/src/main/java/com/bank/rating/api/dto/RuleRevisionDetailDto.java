package com.bank.rating.api.dto;

import com.bank.rating.domain.Rule;

import java.time.Instant;
import java.util.List;

public record RuleRevisionDetailDto(
        String id,
        String ruleId,
        int revisionNumber,
        Instant changedAt,
        String changedBy,
        int changeCount,
        String summary,
        Rule snapshotBefore,
        Rule snapshotAfter,
        List<RuleChangeDto> changes) {
}
