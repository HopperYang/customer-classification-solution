package com.bank.rating.service;

import com.bank.rating.api.dto.RuleChangeDto;
import com.bank.rating.domain.Rule;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class RuleDiffService {

    private static final Map<String, String> FIELD_LABELS = Map.ofEntries(
            Map.entry("name", "规则名称"),
            Map.entry("enabled", "启用状态"),
            Map.entry("priority", "优先级"),
            Map.entry("field", "评分字段"),
            Map.entry("segments", "分段配置"),
            Map.entry("enumScores", "枚举得分"),
            Map.entry("condition", "触发条件"),
            Map.entry("action", "执行动作"),
            Map.entry("description", "规则说明"),
            Map.entry("inheritanceMode", "继承方式"),
            Map.entry("baseRuleId", "基础规则 ID"));

    private final ObjectMapper objectMapper;

    public RuleDiffService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public List<RuleChangeDto> diff(Rule before, Rule after) {
        List<RuleChangeDto> changes = new ArrayList<>();
        compareScalar(changes, "name", before.name(), after.name());
        compareScalar(changes, "enabled", formatEnabled(before.enabled()), formatEnabled(after.enabled()));
        compareScalar(changes, "priority", before.priority(), after.priority());
        compareScalar(changes, "field", before.field(), after.field());
        compareJson(changes, "segments", before.segments(), after.segments());
        compareJson(changes, "enumScores", before.enumScores(), after.enumScores());
        compareJson(changes, "condition", before.condition(), after.condition());
        compareJson(changes, "action", before.action(), after.action());
        compareScalar(changes, "description", before.description(), after.description());
        compareScalar(changes, "inheritanceMode",
                before.inheritanceMode() != null ? before.inheritanceMode().name() : null,
                after.inheritanceMode() != null ? after.inheritanceMode().name() : null);
        compareScalar(changes, "baseRuleId", before.baseRuleId(), after.baseRuleId());
        return changes;
    }

    public String summarize(List<RuleChangeDto> changes) {
        if (changes.isEmpty()) {
            return "无变更";
        }
        if (changes.size() <= 3) {
            return String.join("；", changes.stream().map(RuleChangeDto::label).toList());
        }
        return changes.get(0).label() + " 等 " + changes.size() + " 项变更";
    }

    private void compareScalar(List<RuleChangeDto> changes, String field, Object before, Object after) {
        if (Objects.equals(normalize(before), normalize(after))) {
            return;
        }
        changes.add(new RuleChangeDto(
                field,
                FIELD_LABELS.getOrDefault(field, field),
                display(before),
                display(after)));
    }

    private void compareJson(List<RuleChangeDto> changes, String field, Object before, Object after) {
        if (jsonEquals(before, after)) {
            return;
        }
        changes.add(new RuleChangeDto(
                field,
                FIELD_LABELS.getOrDefault(field, field),
                formatJson(before),
                formatJson(after)));
    }

    private Object normalize(Object value) {
        return value == null ? "" : value;
    }

    private String display(Object value) {
        if (value == null || "".equals(value)) {
            return "—";
        }
        return String.valueOf(value);
    }

    private String formatEnabled(boolean enabled) {
        return enabled ? "启用" : "停用";
    }

    private boolean jsonEquals(Object before, Object after) {
        if (before == null && after == null) {
            return true;
        }
        if (before == null || after == null) {
            return false;
        }
        return formatJson(before).equals(formatJson(after));
    }

    private String formatJson(Object value) {
        if (value == null) {
            return "—";
        }
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            return String.valueOf(value);
        }
    }
}
