package com.bank.rating.makerchecker.domain;

import java.util.List;
import java.util.Map;
import java.util.Set;

public record ApprovalPolicy(
        ConfigDomain domain,
        boolean enabled,
        List<String> makerRoles,
        List<String> checkerRoles,
        int requiredApprovals,
        boolean allowSelfApproval,
        ApprovalMode mode,
        String pageRoute,
        String displayName,
        Map<String, Object> constraints) {

    public ApprovalPolicy {
        if (requiredApprovals < 1) {
            throw new IllegalArgumentException("requiredApprovals must be >= 1");
        }
        makerRoles = List.copyOf(makerRoles);
        checkerRoles = List.copyOf(checkerRoles);
        constraints = constraints != null ? Map.copyOf(constraints) : Map.of();
    }

    public boolean isMakerRole(String role) {
        return role != null && makerRoles.contains(role);
    }

    public boolean isCheckerRole(String role) {
        return role != null && checkerRoles.contains(role);
    }

    @SuppressWarnings("unchecked")
    public Set<String> highRiskLevelsRequiringCompliance() {
        Object value = constraints.get("highRiskLevelsRequireCompliance");
        if (value instanceof List<?> list) {
            return Set.copyOf(list.stream().map(String::valueOf).toList());
        }
        return Set.of();
    }
}
