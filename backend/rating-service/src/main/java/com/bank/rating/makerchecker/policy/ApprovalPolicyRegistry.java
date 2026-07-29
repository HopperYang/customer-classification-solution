package com.bank.rating.makerchecker.policy;

import com.bank.rating.makerchecker.domain.ApprovalMode;
import com.bank.rating.makerchecker.domain.ApprovalPolicy;
import com.bank.rating.makerchecker.domain.ConfigDomain;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 审批策略注册表。默认内置各配置域策略，后续可扩展为从 MongoDB approval_policies 加载。
 */
@Component
public class ApprovalPolicyRegistry {

    private final Map<ConfigDomain, ApprovalPolicy> policies = new EnumMap<>(ConfigDomain.class);

    public ApprovalPolicyRegistry() {
        registerDefaults();
    }

    public Optional<ApprovalPolicy> find(ConfigDomain domain) {
        return Optional.ofNullable(policies.get(domain));
    }

    public ApprovalPolicy require(ConfigDomain domain) {
        return find(domain).orElseThrow(() -> new IllegalArgumentException("未注册的配置域: " + domain));
    }

    public List<ApprovalPolicy> all() {
        return List.copyOf(policies.values());
    }

    public void register(ApprovalPolicy policy) {
        policies.put(policy.domain(), policy);
    }

    private void registerDefaults() {
        register(new ApprovalPolicy(
                ConfigDomain.RULE,
                true,
                List.of("RULE_EDITOR"),
                List.of("RULE_PUBLISHER"),
                1,
                false,
                ApprovalMode.SUBMIT_THEN_APPLY,
                ConfigDomain.RULE.pageRoute(),
                ConfigDomain.RULE.displayName(),
                Map.of()));

        register(new ApprovalPolicy(
                ConfigDomain.FIELD_SCHEMA,
                true,
                List.of("RULE_EDITOR"),
                List.of("RULE_PUBLISHER"),
                1,
                false,
                ApprovalMode.SUBMIT_THEN_APPLY,
                ConfigDomain.FIELD_SCHEMA.pageRoute(),
                ConfigDomain.FIELD_SCHEMA.displayName(),
                Map.of()));

        register(new ApprovalPolicy(
                ConfigDomain.SCORE_MAPPING,
                true,
                List.of("RULE_EDITOR"),
                List.of("RULE_PUBLISHER"),
                1,
                false,
                ApprovalMode.SUBMIT_THEN_APPLY,
                ConfigDomain.SCORE_MAPPING.pageRoute(),
                ConfigDomain.SCORE_MAPPING.displayName(),
                Map.of()));

        register(new ApprovalPolicy(
                ConfigDomain.RISK_LEVEL,
                true,
                List.of("RULE_EDITOR"),
                List.of("COMPLIANCE_OFFICER", "RULE_PUBLISHER"),
                1,
                false,
                ApprovalMode.SUBMIT_THEN_APPLY,
                ConfigDomain.RISK_LEVEL.pageRoute(),
                ConfigDomain.RISK_LEVEL.displayName(),
                Map.of("highRiskLevelsRequireCompliance", List.of("R5", "R4", "R3"))));

        register(new ApprovalPolicy(
                ConfigDomain.CLASSIFICATION_CATEGORY,
                true,
                List.of("RULE_EDITOR"),
                List.of("COMPLIANCE_OFFICER"),
                1,
                false,
                ApprovalMode.DRAFT_THEN_PUBLISH,
                ConfigDomain.CLASSIFICATION_CATEGORY.pageRoute(),
                ConfigDomain.CLASSIFICATION_CATEGORY.displayName(),
                Map.of()));

        register(new ApprovalPolicy(
                ConfigDomain.RULE_SET,
                true,
                List.of("RULE_EDITOR"),
                List.of("RULE_PUBLISHER"),
                1,
                false,
                ApprovalMode.DRAFT_THEN_PUBLISH,
                ConfigDomain.RULE_SET.pageRoute(),
                ConfigDomain.RULE_SET.displayName(),
                Map.of()));
    }
}
