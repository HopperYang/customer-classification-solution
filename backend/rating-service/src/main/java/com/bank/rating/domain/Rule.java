package com.bank.rating.domain;

import java.util.List;
import java.util.Map;

public record Rule(
        String id,
        String ruleSetId,
        CustomerType customerType,
        String name,
        RuleType ruleType,
        int priority,
        boolean enabled,
        String field,
        List<Segment> segments,
        List<EnumScore> enumScores,
        Map<String, Object> condition,
        Map<String, Object> action,
        InheritanceMode inheritanceMode,
        String baseRuleId,
        String ruleCategory,
        boolean locked,
        String description,
        String regulationRef) {

    public boolean isRegulatory() {
        return "REGULATORY".equals(ruleCategory) || locked;
    }
}
