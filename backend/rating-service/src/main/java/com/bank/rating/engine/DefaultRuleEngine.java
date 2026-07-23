package com.bank.rating.engine;

import com.bank.rating.domain.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class DefaultRuleEngine implements RuleEngine {

    private final ConditionEvaluator conditionEvaluator;
    private final SegmentEvaluator segmentEvaluator;
    private final EnumScoreEvaluator enumScoreEvaluator;
    private final boolean includeUnmatched;

    public DefaultRuleEngine(
            ConditionEvaluator conditionEvaluator,
            SegmentEvaluator segmentEvaluator,
            EnumScoreEvaluator enumScoreEvaluator,
            @Value("${rating.rule-hits.include-unmatched:false}") boolean includeUnmatched) {
        this.conditionEvaluator = conditionEvaluator;
        this.segmentEvaluator = segmentEvaluator;
        this.enumScoreEvaluator = enumScoreEvaluator;
        this.includeUnmatched = includeUnmatched;
    }

    @Override
    public RatingResult evaluate(CustomerFacts facts, EffectiveRuleSet ruleSet) {
        List<Rule> sortedRules = ruleSet.rules().stream()
                .filter(Rule::enabled)
                .sorted(Comparator.comparingInt(Rule::priority))
                .toList();

        List<RuleHit> hits = new ArrayList<>();
        int totalScore = 0;
        String forcedLevel = null;
        BigDecimal forcedLimit = null;
        boolean forcedByBlacklist = false;

        for (Rule rule : sortedRules) {
            RuleEvaluation evaluation = evaluateRule(rule, facts);
            if (evaluation.matched() || includeUnmatched) {
                hits.add(evaluation.hit());
            }

            if (!evaluation.matched()) {
                continue;
            }

            switch (rule.ruleType()) {
                case THRESHOLD_RULE, ENUM_SCORE_RULE, SCORE_RULE, COMPOSITE_SCORE_RULE ->
                        totalScore += evaluation.score();
                case BLACKLIST_RULE, OVERRIDE_RULE -> {
                    forcedLevel = evaluation.riskLevelOverride();
                    forcedLimit = evaluation.transferLimit();
                    forcedByBlacklist = rule.ruleType() == RuleType.BLACKLIST_RULE;
                    if (isStopFurther(rule)) {
                        return buildResult(totalScore, forcedLevel, forcedLimit, forcedByBlacklist,
                                hits, ruleSet);
                    }
                }
            }
        }

        if (forcedLevel == null) {
            ScoreMappingEntry mapping = lookupScore(ruleSet.scoreMapping(), totalScore);
            forcedLevel = mapping.riskLevel();
            forcedLimit = mapping.transferLimit();
        }

        return buildResult(totalScore, forcedLevel, forcedLimit, forcedByBlacklist, hits, ruleSet);
    }

    private RuleEvaluation evaluateRule(Rule rule, CustomerFacts facts) {
        return switch (rule.ruleType()) {
            case THRESHOLD_RULE -> evaluateThreshold(rule, facts);
            case ENUM_SCORE_RULE -> evaluateEnumScore(rule, facts);
            case COMPOSITE_SCORE_RULE -> evaluateComposite(rule, facts);
            case SCORE_RULE, BLACKLIST_RULE, OVERRIDE_RULE -> evaluateCondition(rule, facts);
        };
    }

    /**
     * 组合条件得分：按 rows 顺序匹配，首条全部子条件命中即加该行得分。
     * condition 形态：{ type: COMPOSITE_ROWS, rows: [{ label?, score, clauses: [{field,operator,value}] }] }
     */
    @SuppressWarnings("unchecked")
    private RuleEvaluation evaluateComposite(Rule rule, CustomerFacts facts) {
        Map<String, Object> condition = rule.condition();
        if (condition == null || !"COMPOSITE_ROWS".equals(condition.get("type"))) {
            RuleHit hit = new RuleHit(rule.id(), rule.name(), rule.ruleType(), rule.priority(),
                    false, 0, null, rule.name() + " 组合条件未配置");
            return new RuleEvaluation(false, 0, null, null, hit);
        }
        List<Map<String, Object>> rows = (List<Map<String, Object>>) condition.get("rows");
        if (rows == null || rows.isEmpty()) {
            RuleHit hit = new RuleHit(rule.id(), rule.name(), rule.ruleType(), rule.priority(),
                    false, 0, null, rule.name() + " 无组合行");
            return new RuleEvaluation(false, 0, null, null, hit);
        }

        for (int i = 0; i < rows.size(); i++) {
            Map<String, Object> row = rows.get(i);
            List<Map<String, Object>> clauses = (List<Map<String, Object>>) row.get("clauses");
            if (clauses == null || clauses.isEmpty()) {
                continue;
            }
            List<Map<String, Object>> children = new ArrayList<>();
            for (Map<String, Object> clause : clauses) {
                Map<String, Object> compare = new LinkedHashMap<>();
                compare.put("type", "COMPARE");
                compare.put("field", clause.get("field"));
                compare.put("operator", clause.get("operator"));
                compare.put("value", clause.get("value"));
                children.add(compare);
            }
            Map<String, Object> andNode = new LinkedHashMap<>();
            andNode.put("type", "AND");
            andNode.put("children", children);
            if (!conditionEvaluator.matches(andNode, facts)) {
                continue;
            }
            int score = toInt(row.get("score"));
            String label = row.get("label") instanceof String s && !s.isBlank()
                    ? s
                    : ("组合行#" + (i + 1));
            String description = rule.name() + " 命中「" + label + "」→ " + score + " 分";
            RuleHit hit = new RuleHit(rule.id(), rule.name(), rule.ruleType(), rule.priority(),
                    true, score, null, description);
            return new RuleEvaluation(true, score, null, null, hit);
        }

        RuleHit hit = new RuleHit(rule.id(), rule.name(), rule.ruleType(), rule.priority(),
                false, 0, null, rule.name() + " 无组合行命中");
        return new RuleEvaluation(false, 0, null, null, hit);
    }

    private RuleEvaluation evaluateEnumScore(Rule rule, CustomerFacts facts) {
        Object raw = facts.facts().get(rule.field());
        if (raw == null) {
            RuleHit hit = new RuleHit(rule.id(), rule.name(), rule.ruleType(), rule.priority(),
                    false, 0, null, rule.field() + " 缺失");
            return new RuleEvaluation(false, 0, null, null, hit);
        }
        String value = String.valueOf(raw);
        int score = enumScoreEvaluator.evaluate(value, rule.enumScores());
        boolean matched = enumScoreEvaluator.hasMatch(value, rule.enumScores());
        String description = enumScoreEvaluator.describeMatch(value, rule.enumScores(), rule.field());
        RuleHit hit = new RuleHit(rule.id(), rule.name(), rule.ruleType(), rule.priority(),
                matched, score, null, description);
        return new RuleEvaluation(matched, score, null, null, hit);
    }

    private RuleEvaluation evaluateThreshold(Rule rule, CustomerFacts facts) {
        Object raw = facts.facts().get(rule.field());
        if (!(raw instanceof Number number)) {
            RuleHit hit = new RuleHit(rule.id(), rule.name(), rule.ruleType(), rule.priority(),
                    false, 0, null, rule.field() + " 缺失或非数字");
            return new RuleEvaluation(false, 0, null, null, hit);
        }
        int score = segmentEvaluator.evaluate(number, rule.segments());
        boolean matched = score > 0 || hasMatchingSegment(number, rule.segments());
        String description = segmentEvaluator.describeMatch(number, rule.segments(), rule.field());
        RuleHit hit = new RuleHit(rule.id(), rule.name(), rule.ruleType(), rule.priority(),
                matched, score, null, description);
        return new RuleEvaluation(matched, score, null, null, hit);
    }

    private boolean hasMatchingSegment(Number value, List<Segment> segments) {
        return segmentEvaluator.evaluate(value, segments) >= 0 && segments != null && !segments.isEmpty();
    }

    private RuleEvaluation evaluateCondition(Rule rule, CustomerFacts facts) {
        boolean matched = conditionEvaluator.matches(rule.condition(), facts);
        int score = 0;
        String riskLevel = null;
        BigDecimal limit = null;

        if (matched && rule.action() != null) {
            String actionType = (String) rule.action().get("type");
            if ("ADD_SCORE".equals(actionType)) {
                score = toInt(rule.action().get("score"));
            } else if ("FORCE_RISK_LEVEL".equals(actionType)) {
                riskLevel = (String) rule.action().get("riskLevel");
                limit = toBigDecimal(rule.action().get("transferLimit"));
            }
        }

        String description = matched
                ? rule.name() + " 条件命中"
                : rule.name() + " 条件未命中";

        RuleHit hit = new RuleHit(rule.id(), rule.name(), rule.ruleType(), rule.priority(),
                matched, score, riskLevel, description);
        return new RuleEvaluation(matched, score, riskLevel, limit, hit);
    }

    private boolean isStopFurther(Rule rule) {
        if (rule.action() == null) {
            return rule.ruleType() == RuleType.BLACKLIST_RULE;
        }
        Object stop = rule.action().get("stopFurtherEvaluation");
        return stop instanceof Boolean b && b;
    }

    private ScoreMappingEntry lookupScore(ScoreMapping mapping, int totalScore) {
        for (ScoreMappingEntry entry : mapping.mappings()) {
            if (totalScore >= entry.minScore() && totalScore <= entry.maxScore()) {
                return entry;
            }
        }
        return mapping.mappings().stream()
                .filter(e -> mapping.defaultRiskLevel().equals(e.riskLevel()))
                .findFirst()
                .orElse(mapping.mappings().get(0));
    }

    private RatingResult buildResult(int totalScore, String riskLevel, BigDecimal transferLimit,
                                     boolean forcedByBlacklist, List<RuleHit> hits,
                                     EffectiveRuleSet ruleSet) {
        return new RatingResult(
                totalScore,
                riskLevel,
                transferLimit,
                forcedByBlacklist,
                hits,
                ruleSet.ruleSet().id(),
                ruleSet.ruleSet().version());
    }

    private int toInt(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        return 0;
    }

    private BigDecimal toBigDecimal(Object value) {
        if (value instanceof Number number) {
            return BigDecimal.valueOf(number.longValue());
        }
        return BigDecimal.ZERO;
    }

    private record RuleEvaluation(
            boolean matched, int score, String riskLevelOverride,
            BigDecimal transferLimit, RuleHit hit) {
    }
}
