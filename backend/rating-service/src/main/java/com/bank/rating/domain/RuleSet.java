package com.bank.rating.domain;

import java.util.List;

public record RuleSet(
        String id,
        CustomerType customerType,
        String baseRuleSetId,
        int version,
        String status,
        List<String> ruleIds) {
}
