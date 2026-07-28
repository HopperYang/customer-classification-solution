package com.bank.rating.service;

import com.bank.rating.api.dto.ValidationIssueDto;
import com.bank.rating.api.dto.ValidationResultDto;
import com.bank.rating.domain.*;
import com.bank.rating.persistence.StrategyStore;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class RuleValidationService {

    private final StrategyStore strategyStore;

    public RuleValidationService(StrategyStore strategyStore) {
        this.strategyStore = strategyStore;
    }

    public ValidationResultDto validate(List<Rule> rules, CustomerType customerType) {
        List<FieldSchema> schemas = strategyStore.getFieldSchemas();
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
            case COMPOSITE_SCORE_RULE -> validateComposite(rule, schemas, path, issues);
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
        boolean hasDefault = false;
        for (int i = 0; i < rule.enumScores().size(); i++) {
            EnumScore entry = rule.enumScores().get(i);
            if (entry.value() == null || entry.value().isBlank()) {
                issues.add(error(path + ".enumScores[" + i + "].value", "REQUIRED", "枚举值不能为空"));
            } else if (!seen.add(entry.value())) {
                issues.add(error(path + ".enumScores[" + i + "].value", "DUPLICATE", "枚举值重复: " + entry.value()));
            } else if (EnumScore.isDefault(entry.value())) {
                hasDefault = true;
            } else if (schema != null && !schema.effectiveEnumCodes().contains(entry.value())) {
                // 邮箱域名等自由列表不校验字段枚举域；仅当字段声明了枚举域才校验
                if (schema.effectiveEnumCodes() != null && !schema.effectiveEnumCodes().isEmpty()) {
                    issues.add(error(path + ".enumScores[" + i + "].value", "INVALID_ENUM",
                            "字段 " + rule.field() + " 不支持枚举值: " + entry.value()));
                }
            }
        }
        if (!hasDefault) {
            issues.add(error(path + ".enumScores", "MISSING_DEFAULT",
                    "枚举评分规则须包含「其他」默认项（" + EnumScore.DEFAULT_VALUE + "）"));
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

    @SuppressWarnings("unchecked")
    private void validateComposite(Rule rule, Map<String, FieldSchema> schemas, String path,
                                   List<ValidationIssueDto> issues) {
        Map<String, Object> condition = rule.condition();
        if (condition == null || !"COMPOSITE_ROWS".equals(condition.get("type"))) {
            issues.add(error(path + ".condition", "REQUIRED", "组合规则须配置 COMPOSITE_ROWS"));
            return;
        }
        List<Map<String, Object>> rows = (List<Map<String, Object>>) condition.get("rows");
        if (rows == null || rows.isEmpty()) {
            issues.add(error(path + ".condition.rows", "REQUIRED", "至少配置一行组合条件"));
            return;
        }
        for (int i = 0; i < rows.size(); i++) {
            Map<String, Object> row = rows.get(i);
            String rowPath = path + ".condition.rows[" + i + "]";
            if (row.get("score") == null) {
                issues.add(error(rowPath + ".score", "REQUIRED", "组合行须设置得分"));
            }
            List<Map<String, Object>> clauses = (List<Map<String, Object>>) row.get("clauses");
            if (clauses == null || clauses.isEmpty()) {
                issues.add(error(rowPath + ".clauses", "REQUIRED", "组合行至少需要一个条件"));
                continue;
            }
            if (clauses.size() < 2) {
                issues.add(error(rowPath + ".clauses", "TOO_FEW", "组合行建议至少两个条件（如年龄+职业）"));
            }
            for (int j = 0; j < clauses.size(); j++) {
                Map<String, Object> clause = clauses.get(j);
                String field = clause.get("field") instanceof String f ? f : null;
                if (field == null || !schemas.containsKey(field)) {
                    issues.add(error(rowPath + ".clauses[" + j + "].field", "UNKNOWN_FIELD",
                            "未知字段: " + field));
                }
                if (clause.get("operator") == null) {
                    issues.add(error(rowPath + ".clauses[" + j + "].operator", "REQUIRED", "比较符不能为空"));
                }
            }
        }
    }

    private ValidationIssueDto error(String path, String code, String message) {
        return new ValidationIssueDto(path, null, code, message, "error");
    }
}
