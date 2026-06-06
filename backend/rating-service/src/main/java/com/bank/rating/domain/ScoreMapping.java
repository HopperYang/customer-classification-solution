package com.bank.rating.domain;

import java.util.List;

public record ScoreMapping(
        String id,
        CustomerType customerType,
        List<ScoreMappingEntry> mappings,
        String defaultRiskLevel) {
}
