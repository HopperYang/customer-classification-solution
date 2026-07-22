package com.bank.rating.service;

import com.bank.rating.api.dto.ChangeRequestDto;
import com.bank.rating.domain.Rule;
import com.bank.rating.domain.SpecialCityForceConfig;
import com.bank.rating.persistence.StrategyStore;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class SpecialCityConfigService {

    public static final String SPECIAL_CITY_RULE_ID = "rule_special_city_force";

    private final StrategyStore strategyStore;
    private final ChangeRequestService changeRequestService;

    public SpecialCityConfigService(StrategyStore strategyStore,
                                    ChangeRequestService changeRequestService) {
        this.strategyStore = strategyStore;
        this.changeRequestService = changeRequestService;
    }

    public SpecialCityForceConfig get() {
        return fromRule(strategyStore.getRule(SPECIAL_CITY_RULE_ID));
    }

    public ChangeRequestDto submitUpdate(SpecialCityForceConfig request) {
        Rule existing = strategyStore.getRule(SPECIAL_CITY_RULE_ID);
        List<String> cityCodes = normalizeCityCodes(request.cityCodes());
        if (cityCodes.isEmpty()) {
            throw new IllegalArgumentException("特殊城市名单不能为空");
        }
        String riskLevel = request.riskLevel() == null || request.riskLevel().isBlank()
                ? extractRiskLevel(existing.action())
                : request.riskLevel().trim();

        Map<String, Object> condition = new LinkedHashMap<>();
        condition.put("type", "COMPARE");
        condition.put("field", "accountOpenCity");
        condition.put("operator", "IN");
        condition.put("value", cityCodes);

        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "FORCE_RISK_LEVEL");
        action.put("riskLevel", riskLevel);
        action.put("stopFurtherEvaluation", request.stopFurtherEvaluation());

        Rule proposed = new Rule(
                existing.id(),
                existing.ruleSetId(),
                existing.customerType(),
                request.name() != null && !request.name().isBlank() ? request.name() : existing.name(),
                existing.ruleType(),
                existing.priority(),
                request.enabled(),
                existing.field(),
                existing.segments(),
                existing.enumScores(),
                condition,
                action,
                existing.inheritanceMode(),
                existing.baseRuleId(),
                existing.ruleCategory(),
                existing.locked(),
                request.description() != null ? request.description() : existing.description(),
                existing.regulationRef());

        return changeRequestService.createAndSubmitRuleUpdate(SPECIAL_CITY_RULE_ID, proposed);
    }

    static SpecialCityForceConfig fromRule(Rule rule) {
        return new SpecialCityForceConfig(
                rule.id(),
                extractCityCodes(rule.condition()),
                extractRiskLevel(rule.action()),
                rule.enabled(),
                extractStop(rule.action()),
                rule.name(),
                rule.description());
    }

    static List<String> normalizeCityCodes(List<String> raw) {
        if (raw == null) {
            return List.of();
        }
        return raw.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .collect(Collectors.toCollection(ArrayList::new));
    }

    @SuppressWarnings("unchecked")
    static List<String> extractCityCodes(Map<String, Object> condition) {
        if (condition == null) {
            return List.of();
        }
        Object value = condition.get("value");
        if (value instanceof List<?> list) {
            return list.stream()
                    .filter(Objects::nonNull)
                    .map(Object::toString)
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();
        }
        if (value != null) {
            String s = value.toString().trim();
            return s.isEmpty() ? List.of() : List.of(s);
        }
        return List.of();
    }

    static String extractRiskLevel(Map<String, Object> action) {
        if (action == null || action.get("riskLevel") == null) {
            return "R3_HIGH";
        }
        return action.get("riskLevel").toString();
    }

    static boolean extractStop(Map<String, Object> action) {
        if (action == null || action.get("stopFurtherEvaluation") == null) {
            return true;
        }
        Object v = action.get("stopFurtherEvaluation");
        if (v instanceof Boolean b) {
            return b;
        }
        return Boolean.parseBoolean(v.toString());
    }
}
