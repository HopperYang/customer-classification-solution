package com.bank.rating.service;

import com.bank.rating.domain.*;
import com.bank.rating.persistence.StrategyStore;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class RuleResolver {

    private final StrategyStore strategyStore;

    public RuleResolver(StrategyStore strategyStore) {
        this.strategyStore = strategyStore;
    }

    public EffectiveRuleSet resolve(CustomerType customerType) {
        if (customerType == CustomerType.BASE) {
            return loadForType(CustomerType.BASE);
        }

        EffectiveRuleSet base = loadForType(CustomerType.BASE);
        EffectiveRuleSet typeSet = loadForType(customerType);

        Map<String, Rule> merged = new LinkedHashMap<>();
        for (Rule rule : base.rules()) {
            merged.put(rule.id(), rule);
        }

        for (Rule overlay : typeSet.rules()) {
            InheritanceMode mode = overlay.inheritanceMode() != null
                    ? overlay.inheritanceMode() : InheritanceMode.APPEND;
            switch (mode) {
                case DISABLE -> {
                    if (overlay.baseRuleId() != null) {
                        merged.remove(overlay.baseRuleId());
                    }
                }
                case OVERRIDE -> {
                    if (overlay.baseRuleId() != null) {
                        merged.remove(overlay.baseRuleId());
                    }
                    merged.put(overlay.id(), overlay);
                }
                case APPEND -> merged.put(overlay.id(), overlay);
                case INHERIT -> { /* no-op */ }
            }
        }

        List<Rule> rules = merged.values().stream()
                .sorted(Comparator.comparingInt(Rule::priority))
                .toList();

        ScoreMapping scoreMapping = strategyStore.getScoreMapping(customerType);

        return new EffectiveRuleSet(typeSet.ruleSet(), rules, scoreMapping);
    }

    private EffectiveRuleSet loadForType(CustomerType type) {
        RuleSet ruleSet = strategyStore.getActiveRuleSet(type);
        List<Rule> rules = strategyStore.getRulesByRuleSetId(ruleSet.id());
        ScoreMapping scoreMapping = strategyStore.getScoreMapping(type);
        return new EffectiveRuleSet(ruleSet, rules, scoreMapping);
    }
}
