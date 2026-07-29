package com.bank.rating.makerchecker.security;

import com.bank.rating.makerchecker.domain.ApprovalPolicy;
import com.bank.rating.makerchecker.domain.ChangeRequest;
import com.bank.rating.makerchecker.domain.ConfigDomain;
import com.bank.rating.makerchecker.policy.ApprovalPolicyRegistry;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

@Component("makerCheckerAuth")
public class MakerCheckerAuthorization {

    private final ApprovalPolicyRegistry policyRegistry;

    public MakerCheckerAuthorization(ApprovalPolicyRegistry policyRegistry) {
        this.policyRegistry = policyRegistry;
    }

    public boolean canSubmit(Authentication auth, ConfigDomain domain) {
        ApprovalPolicy policy = policyRegistry.require(domain);
        if (!policy.enabled() || policy.mode() == com.bank.rating.makerchecker.domain.ApprovalMode.DISABLED) {
            return true;
        }
        return hasAnyRole(auth, policy.makerRoles());
    }

    public boolean canApprove(Authentication auth, ChangeRequest request) {
        ApprovalPolicy policy = policyRegistry.require(request.domain());
        if (!policy.isCheckerRole(extractRole(auth))) {
            return false;
        }
        if (!policy.allowSelfApproval() && isSameUser(auth, request.makerUsername())) {
            return false;
        }
        return satisfiesDomainConstraints(policy, request, extractRole(auth));
    }

    public boolean canApprove(Authentication auth, ConfigDomain domain) {
        ApprovalPolicy policy = policyRegistry.require(domain);
        return policy.isCheckerRole(extractRole(auth));
    }

    private boolean satisfiesDomainConstraints(ApprovalPolicy policy, ChangeRequest request, String checkerRole) {
        var highRiskLevels = policy.highRiskLevelsRequiringCompliance();
        if (highRiskLevels.isEmpty()) {
            return true;
        }
        String levelCode = extractLevelCode(request);
        if (levelCode == null || !highRiskLevels.contains(levelCode)) {
            return true;
        }
        return "COMPLIANCE_OFFICER".equals(checkerRole);
    }

    private String extractLevelCode(ChangeRequest request) {
        if (request.payloadAfter() == null) {
            return null;
        }
        Object level = request.payloadAfter().get("levelCode");
        if (level == null) {
            level = request.payloadAfter().get("riskLevel");
        }
        return level != null ? level.toString() : null;
    }

    private boolean hasAnyRole(Authentication auth, Iterable<String> roles) {
        String currentRole = extractRole(auth);
        for (String role : roles) {
            if (role.equals(currentRole)) {
                return true;
            }
        }
        return false;
    }

    private String extractRole(Authentication auth) {
        if (auth == null) {
            return null;
        }
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.substring("ROLE_".length()))
                .findFirst()
                .orElse(null);
    }

    private boolean isSameUser(Authentication auth, String username) {
        return auth != null && username != null && username.equals(auth.getName());
    }
}
