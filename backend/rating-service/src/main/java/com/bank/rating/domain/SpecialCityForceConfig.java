package com.bank.rating.domain;

import java.util.List;

/**
 * BR-005 特殊开户城市强制定级配置（底层映射到 rule_special_city_force）。
 */
public record SpecialCityForceConfig(
        String ruleId,
        List<String> cityCodes,
        String riskLevel,
        boolean enabled,
        boolean stopFurtherEvaluation,
        String name,
        String description) {
}
