package com.bank.rating.service;

import com.bank.rating.api.dto.RuleChangeDto;
import com.bank.rating.api.dto.RuleRevisionCompareDto;
import com.bank.rating.api.dto.RuleRevisionDetailDto;
import com.bank.rating.api.dto.RuleRevisionSummaryDto;
import com.bank.rating.domain.CustomerType;
import com.bank.rating.domain.EffectiveRuleSet;
import com.bank.rating.domain.FieldSchema;
import com.bank.rating.domain.RiskLevelConfig;
import com.bank.rating.domain.Rule;
import com.bank.rating.infrastructure.cep.CepClient;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class RuleManagementService {

    private final CepClient cepClient;
    private final RuleResolver ruleResolver;
    private final RuleDiffService ruleDiffService;

    public RuleManagementService(CepClient cepClient, RuleResolver ruleResolver, RuleDiffService ruleDiffService) {
        this.cepClient = cepClient;
        this.ruleResolver = ruleResolver;
        this.ruleDiffService = ruleDiffService;
    }

    public List<FieldSchema> getFieldSchemas() {
        return cepClient.getFieldSchemas();
    }

    public EffectiveRuleSet getEffectiveRules(CustomerType type) {
        return ruleResolver.resolve(type);
    }

    public Rule saveRule(Rule rule) {
        Rule existing = cepClient.getRule(rule.id());
        if (existing.isRegulatory()) {
            throw new IllegalStateException("监管规则不允许修改: " + rule.id());
        }

        List<RuleChangeDto> changes = ruleDiffService.diff(existing, rule);
        if (!changes.isEmpty()) {
            Map<String, Object> revisionBody = new LinkedHashMap<>();
            revisionBody.put("changedBy", currentUsername());
            revisionBody.put("changeCount", changes.size());
            revisionBody.put("summary", ruleDiffService.summarize(changes));
            revisionBody.put("snapshotBefore", cepClient.ruleToSnapshot(existing));
            revisionBody.put("snapshotAfter", cepClient.ruleToSnapshot(rule));
            revisionBody.put("changes", changes.stream()
                    .map(change -> Map.<String, Object>of(
                            "field", change.field(),
                            "label", change.label(),
                            "oldValue", change.oldValue(),
                            "newValue", change.newValue()))
                    .toList());
            cepClient.saveRuleRevision(rule.id(), revisionBody);
        }

        return cepClient.updateRule(rule);
    }

    public List<RuleRevisionSummaryDto> getRuleRevisions(String ruleId) {
        return cepClient.getRuleRevisions(ruleId).stream().map(this::toSummary).toList();
    }

    public RuleRevisionDetailDto getRuleRevision(String revisionId) {
        Map<String, Object> doc = cepClient.getRuleRevision(revisionId);
        return toDetail(doc);
    }

    public RuleRevisionCompareDto compareRevisions(String fromRevisionId, String toRevisionId) {
        RuleRevisionDetailDto from = getRuleRevision(fromRevisionId);
        RuleRevisionDetailDto to = getRuleRevision(toRevisionId);
        List<RuleChangeDto> changes = ruleDiffService.diff(from.snapshotAfter(), to.snapshotAfter());
        return new RuleRevisionCompareDto(
                fromRevisionId,
                toRevisionId,
                from.revisionNumber(),
                to.revisionNumber(),
                changes);
    }

    public List<RiskLevelConfig> getRiskLevelConfigs() {
        return cepClient.getRiskLevelConfigs();
    }

    public List<Map<String, Object>> getRatingHistory(String customerId) {
        return cepClient.getRatingHistory(customerId);
    }

    private RuleRevisionSummaryDto toSummary(Map<String, Object> doc) {
        return new RuleRevisionSummaryDto(
                (String) doc.get("id"),
                (String) doc.get("ruleId"),
                cepClientToInt(doc.get("revisionNumber")),
                cepClient.parseInstant(doc.get("changedAt")),
                (String) doc.get("changedBy"),
                cepClientToInt(doc.get("changeCount")),
                (String) doc.get("summary"));
    }

    private RuleRevisionDetailDto toDetail(Map<String, Object> doc) {
        @SuppressWarnings("unchecked")
        Map<String, Object> before = (Map<String, Object>) doc.get("snapshotBefore");
        @SuppressWarnings("unchecked")
        Map<String, Object> after = (Map<String, Object>) doc.get("snapshotAfter");
        List<RuleChangeDto> changes = cepClient.castChangeList(doc.get("changes")).stream()
                .map(item -> new RuleChangeDto(
                        (String) item.get("field"),
                        (String) item.get("label"),
                        (String) item.get("oldValue"),
                        (String) item.get("newValue")))
                .toList();
        return new RuleRevisionDetailDto(
                (String) doc.get("id"),
                (String) doc.get("ruleId"),
                cepClientToInt(doc.get("revisionNumber")),
                cepClient.parseInstant(doc.get("changedAt")),
                (String) doc.get("changedBy"),
                cepClientToInt(doc.get("changeCount")),
                (String) doc.get("summary"),
                before != null ? cepClient.ruleFromSnapshot(before) : null,
                after != null ? cepClient.ruleFromSnapshot(after) : null,
                changes);
    }

    private int cepClientToInt(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        return 0;
    }

    private String currentUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getName() != null) {
            return auth.getName();
        }
        return "system";
    }
}
