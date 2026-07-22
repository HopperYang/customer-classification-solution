package com.bank.rating.service;

import com.bank.rating.domain.*;
import com.bank.rating.persistence.StrategyStore;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

/**
 * BR-009：评分规则使用统一规则集（BASE）；仅得分→等级映射按 customerType 区分。
 */
@Service
public class RuleResolver {

    private final StrategyStore strategyStore;

    public RuleResolver(StrategyStore strategyStore) {
        this.strategyStore = strategyStore;
    }

    public EffectiveRuleSet resolve(CustomerType customerType) {
        RuleSet unified = strategyStore.getActiveRuleSet(CustomerType.BASE);
        List<Rule> rules = strategyStore.getRulesByRuleSetId(unified.id()).stream()
                .sorted(Comparator.comparingInt(Rule::priority))
                .toList();
        ScoreMapping scoreMapping = strategyStore.getScoreMapping(customerType);
        return new EffectiveRuleSet(unified, rules, scoreMapping);
    }
}
