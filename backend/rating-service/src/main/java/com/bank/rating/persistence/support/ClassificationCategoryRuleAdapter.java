package com.bank.rating.persistence.support;

import com.bank.rating.persistence.model.*;

import java.util.*;

/**
 * 将 classification-category 规则定义转换为引擎可用的 Rule / FieldSchema。
 */
public final class ClassificationCategoryRuleAdapter {

    private static final String LOCAL_REGULATION_CHECK = "LOCAL_REGULATION_CHECK";

    private ClassificationCategoryRuleAdapter() {
    }

    public static List<FieldSchemaDocument> toFieldSchemas(List<ClassificationCategoryDocument> categories) {
        return categories.stream().map(ClassificationCategoryRuleAdapter::toFieldSchema).toList();
    }

    public static List<RuleDocument> toRules(List<ClassificationCategoryDocument> categories, String ruleSetId) {
        List<RuleDocument> rules = new ArrayList<>();
        int priority = 1;
        for (ClassificationCategoryDocument category : categories) {
            rules.add(toRule(category, ruleSetId, priority++));
        }
        return rules;
    }

    public static RuleSetDocument toRuleSet(String setCode, List<String> ruleIds) {
        RuleSetDocument ruleSet = new RuleSetDocument();
        ruleSet.setId("ruleset_" + setCode.toLowerCase() + "_active");
        ruleSet.setCustomerType("BASE");
        ruleSet.setVersion(1);
        ruleSet.setStatus("ACTIVE");
        ruleSet.setRuleIds(ruleIds);
        return ruleSet;
    }

    private static FieldSchemaDocument toFieldSchema(ClassificationCategoryDocument category) {
        FieldSchemaDocument schema = new FieldSchemaDocument();
        schema.setFieldKey(category.getRatingInputFieldCode());
        schema.setDisplayName(category.getRatingInputFieldChinese());
        schema.setDataType("ENUM");
        schema.setOperators(List.of("EQ", "IN"));
        schema.setEnumValues(category.getRatingInputSegmentations().stream()
                .map(RatingInputSegmentation::getRatingInputSegmentationCode)
                .toList());
        schema.setEnumItems(category.getRatingInputSegmentations().stream().map(seg -> {
            EnumItemDocument item = new EnumItemDocument();
            item.setCode(seg.getRatingInputSegmentationCode());
            item.setLabelChinese(seg.getRatingInputSegmentationChinese());
            item.setLabelEnglish(seg.getRatingInputSegmentationEnglish());
            item.setEnabled(true);
            return item;
        }).toList());
        schema.setValueSource("classification-category");
        return schema;
    }

    private static RuleDocument toRule(ClassificationCategoryDocument category, String ruleSetId, int priority) {
        String fieldCode = category.getRatingInputFieldCode();
        String ruleId = "rule_" + category.getRatingInputSetCode() + "_" + fieldCode;

        RuleDocument rule = new RuleDocument();
        rule.setId(ruleId);
        rule.setRuleSetId(ruleSetId);
        rule.setCustomerType("BASE");
        rule.setName(category.getRatingInputFieldChinese());
        rule.setPriority(priority);
        rule.setEnabled(category.getValidStatus() == 1);
        rule.setField(fieldCode);
        rule.setDescription(category.getRatingInputFieldEnglish());

        if (LOCAL_REGULATION_CHECK.equals(fieldCode)) {
            rule.setRuleType("BLACKLIST_RULE");
            rule.setRuleCategory("REGULATORY");
            rule.setLocked(true);
            rule.setCondition(compare(fieldCode, "EQ", "I"));
            rule.setAction(forceLevel("R4_VERY_HIGH", 5_000));
            return rule;
        }

        rule.setRuleType("ENUM_SCORE_RULE");
        rule.setRuleCategory("BUSINESS");
        rule.setLocked(false);
        rule.setEnumScores(toEnumScores(category.getRatingInputSegmentations()));
        return rule;
    }

    private static List<Map<String, Object>> toEnumScores(List<RatingInputSegmentation> segmentations) {
        List<Map<String, Object>> scores = new ArrayList<>();
        for (RatingInputSegmentation seg : segmentations) {
            String rawScore = seg.getRatingInputSegmentationScore();
            if (rawScore == null || rawScore.isBlank()) {
                continue;
            }
            scores.add(enumScore(seg.getRatingInputSegmentationCode(), Integer.parseInt(rawScore)));
        }
        return scores;
    }

    private static Map<String, Object> enumScore(String value, int score) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("value", value);
        entry.put("score", score);
        return entry;
    }

    private static Map<String, Object> forceLevel(String riskLevel, long transferLimit) {
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "FORCE_RISK_LEVEL");
        action.put("riskLevel", riskLevel);
        action.put("transferLimit", transferLimit);
        action.put("stopFurtherEvaluation", true);
        return action;
    }

    private static Map<String, Object> compare(String field, String operator, Object value) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("type", "COMPARE");
        node.put("field", field);
        node.put("operator", operator);
        node.put("value", value);
        return node;
    }
}
