package com.bank.rating.service;

import com.bank.rating.domain.*;
import com.bank.rating.infrastructure.cep.CepClient;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class RuleResolver {

    private final CepClient cepClient;

    public RuleResolver(CepClient cepClient) {
        this.cepClient = cepClient;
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

        ScoreMapping scoreMapping = cepClient.getScoreMapping(customerType);

        return new EffectiveRuleSet(typeSet.ruleSet(), rules, scoreMapping);
    }

    private EffectiveRuleSet loadForType(CustomerType type) {
        RuleSet ruleSet = cepClient.getActiveRuleSet(type);
        List<Rule> rules = cepClient.getRulesByRuleSetId(ruleSet.id());
        ScoreMapping scoreMapping = cepClient.getScoreMapping(type);
        return new EffectiveRuleSet(ruleSet, rules, scoreMapping);
    }
}
