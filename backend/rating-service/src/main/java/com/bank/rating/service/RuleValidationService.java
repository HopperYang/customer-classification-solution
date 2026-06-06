package com.bank.rating.service;

import com.bank.rating.api.dto.ValidationIssueDto;
import com.bank.rating.api.dto.ValidationResultDto;
import com.bank.rating.domain.*;
import com.bank.rating.infrastructure.cep.CepClient;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class RuleValidationService {

    private final CepClient cepClient;

    public RuleValidationService(CepClient cepClient) {
        this.cepClient = cepClient;
    }

    public ValidationResultDto validate(List<Rule> rules, CustomerType customerType) {
        List<FieldSchema> schemas = cepClient.getFieldSchemas();
        Map<String, FieldSchema> schemaMap = new HashMap<>();
        schemas.forEach(s -> schemaMap.put(s.fieldKey(), s));

        List<ValidationIssueDto> issues = new ArrayList<>();
        for (int i = 0; i < rules.size(); i++) {
            Rule rule = rules.get(i);
            validateRule(rule, schemaMap, "rules[" + i + "]", issues);
        }

        if (rules.stream().noneMatch(Rule::enabled)) {
            issues.add(error("rules", "NO_ENABLED_RULE", "至少需要一条启用的规则"));
        }

        return new ValidationResultDto(issues.stream().noneMatch(i -> "error".equals(i.severity())), issues);
    }

    private void validateRule(Rule rule, Map<String, FieldSchema> schemas, String path,
                              List<ValidationIssueDto> issues) {
        if (rule.name() == null || rule.name().isBlank()) {
            issues.add(error(path + ".name", "REQUIRED", "规则名称不能为空"));
        }
        if (rule.ruleType() == null) {
            issues.add(error(path + ".ruleType", "REQUIRED", "规则类型不能为空"));
            return;
        }

        switch (rule.ruleType()) {
            case THRESHOLD_RULE -> validateThreshold(rule, schemas, path, issues);
            case ENUM_SCORE_RULE -> validateEnumScore(rule, schemas, path, issues);
            case SCORE_RULE, BLACKLIST_RULE, OVERRIDE_RULE -> validateConditionRule(rule, schemas, path, issues);
        }

        if (rule.inheritanceMode() == InheritanceMode.OVERRIDE
                || rule.inheritanceMode() == InheritanceMode.DISABLE) {
            if (rule.baseRuleId() == null || rule.baseRuleId().isBlank()) {
                issues.add(error(path + ".baseRuleId", "REQUIRED", "覆盖/禁用规则必须指定 baseRuleId"));
            }
        }
    }

    private void validateThreshold(Rule rule, Map<String, FieldSchema> schemas, String path,
                                   List<ValidationIssueDto> issues) {
        if (rule.field() == null || !schemas.containsKey(rule.field())) {
            issues.add(error(path + ".field", "UNKNOWN_FIELD", "未知字段: " + rule.field()));
        }
        if (rule.segments() == null || rule.segments().isEmpty()) {
            issues.add(error(path + ".segments", "REQUIRED", "分段规则至少需要一个分段"));
            return;
        }
        List<Segment> sorted = new ArrayList<>(rule.segments());
        sorted.sort(Comparator.comparing(s -> s.min() == null ? Double.NEGATIVE_INFINITY : s.min()));
        for (int i = 0; i < sorted.size(); i++) {
            Segment seg = sorted.get(i);
            if (seg.min() != null && seg.max() != null && seg.min() >= seg.max()) {
                issues.add(error(path + ".segments[" + i + "]", "INVALID_RANGE", "min 必须小于 max"));
            }
            if (i > 0) {
                Segment prev = sorted.get(i - 1);
                double prevEnd = prev.max() == null ? Double.POSITIVE_INFINITY : prev.max();
                double currStart = seg.min() == null ? Double.NEGATIVE_INFINITY : seg.min();
                if (currStart < prevEnd) {
                    issues.add(error(path + ".segments[" + i + "]", "SEGMENT_OVERLAP", "分段与上一段重叠"));
                }
            }
        }
    }

    private void validateEnumScore(Rule rule, Map<String, FieldSchema> schemas, String path,
                                   List<ValidationIssueDto> issues) {
        FieldSchema schema = rule.field() != null ? schemas.get(rule.field()) : null;
        if (rule.field() == null || schema == null) {
            issues.add(error(path + ".field", "UNKNOWN_FIELD", "未知字段: " + rule.field()));
        }
        if (rule.enumScores() == null || rule.enumScores().isEmpty()) {
            issues.add(error(path + ".enumScores", "REQUIRED", "枚举评分规则至少需要一个取值配置"));
            return;
        }
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < rule.enumScores().size(); i++) {
            EnumScore entry = rule.enumScores().get(i);
            if (entry.value() == null || entry.value().isBlank()) {
                issues.add(error(path + ".enumScores[" + i + "].value", "REQUIRED", "枚举值不能为空"));
            } else if (!seen.add(entry.value())) {
                issues.add(error(path + ".enumScores[" + i + "].value", "DUPLICATE", "枚举值重复: " + entry.value()));
            } else if (schema != null && schema.enumValues() != null
                    && !schema.enumValues().contains(entry.value())) {
                issues.add(error(path + ".enumScores[" + i + "].value", "INVALID_ENUM",
                        "字段 " + rule.field() + " 不支持枚举值: " + entry.value()));
            }
        }
    }

    private void validateConditionRule(Rule rule, Map<String, FieldSchema> schemas, String path,
                                       List<ValidationIssueDto> issues) {
        if (rule.condition() == null || rule.condition().isEmpty()) {
            issues.add(error(path + ".condition", "REQUIRED", "条件不能为空"));
        }
        if (rule.ruleType() == RuleType.BLACKLIST_RULE) {
            if (rule.action() == null || rule.action().get("riskLevel") == null) {
                issues.add(error(path + ".action", "REQUIRED", "黑名单规则必须指定强制风险等级"));
            }
        }
    }

    private ValidationIssueDto error(String path, String code, String message) {
        return new ValidationIssueDto(path, null, code, message, "error");
    }
}
