package com.bank.rating.domain;

import java.util.List;

public record EffectiveRuleSet(
        RuleSet ruleSet,
        List<Rule> rules,
        ScoreMapping scoreMapping) {
}
