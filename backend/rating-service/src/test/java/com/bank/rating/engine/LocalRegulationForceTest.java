package com.bank.rating.engine;

import com.bank.rating.domain.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BR-005：地方监管取值「涉及」强制等级短路；「未涉及」「其他」继续后续规则。
 */
class LocalRegulationForceTest {

    private final DefaultRuleEngine engine = new DefaultRuleEngine(
            new ConditionEvaluator(), new SegmentEvaluator(), new EnumScoreEvaluator(), false);

    @Test
    void involved_forcesConfiguredLevelAndStops() {
        Rule local = localRegulationRule("R3_HIGH");
        Rule age = ageScoreRule(15);
        RatingResult result = evaluate(Map.of("LOCAL_REGULATION_CHECK", "涉及", "age", 30),
                List.of(local, age));

        assertEquals("R3_HIGH", result.riskLevel());
        assertTrue(result.forcedByBlacklist());
        assertEquals(0, result.totalScore());
        assertTrue(result.ruleHits().stream().noneMatch(h -> "rule_age".equals(h.ruleId()) && h.matched()));
    }

    @Test
    void notInvolved_continuesToNextRule() {
        Rule local = localRegulationRule("R3_HIGH");
        Rule age = ageScoreRule(15);
        RatingResult result = evaluate(Map.of("LOCAL_REGULATION_CHECK", "未涉及", "age", 30),
                List.of(local, age));

        assertEquals(15, result.totalScore());
        assertFalse(result.forcedByBlacklist());
        assertEquals("R2_MEDIUM", result.riskLevel());
    }

    @Test
    void other_continuesToNextRule() {
        Rule local = localRegulationRule("R3_HIGH");
        Rule age = ageScoreRule(15);
        RatingResult result = evaluate(Map.of("LOCAL_REGULATION_CHECK", "其他", "age", 30),
                List.of(local, age));

        assertEquals(15, result.totalScore());
        assertFalse(result.forcedByBlacklist());
    }

    private RatingResult evaluate(Map<String, Object> facts, List<Rule> rules) {
        ScoreMapping mapping = new ScoreMapping(
                "m", CustomerType.RETAIL,
                List.of(
                        new ScoreMappingEntry(0, 9, "R3_HIGH", BigDecimal.TEN),
                        new ScoreMappingEntry(10, 999, "R2_MEDIUM", BigDecimal.valueOf(100))),
                "R2_MEDIUM");
        RuleSet rs = new RuleSet("rs", CustomerType.BASE, null, 1, "ACTIVE",
                rules.stream().map(Rule::id).toList());
        return engine.evaluate(
                new CustomerFacts("c1", CustomerType.RETAIL, facts),
                new EffectiveRuleSet(rs, rules, mapping));
    }

    private static Rule localRegulationRule(String level) {
        return new Rule(
                "rule_AO_LOCAL_REGULATION_CHECK", "rs", CustomerType.BASE, "地方监管",
                RuleType.BLACKLIST_RULE, 1, true, "LOCAL_REGULATION_CHECK",
                null, null,
                Map.of("type", "COMPARE", "field", "LOCAL_REGULATION_CHECK", "operator", "EQ", "value", "涉及"),
                Map.of("type", "FORCE_RISK_LEVEL", "riskLevel", level, "stopFurtherEvaluation", true),
                InheritanceMode.INHERIT, null, "BUSINESS", false, null, null);
    }

    private static Rule ageScoreRule(int score) {
        return new Rule(
                "rule_age", "rs", CustomerType.BASE, "年龄",
                RuleType.THRESHOLD_RULE, 100, true, "age",
                List.of(new Segment(0d, 100d, true, true, score)),
                null, null, null,
                InheritanceMode.INHERIT, null, "BUSINESS", false, null, null);
    }
}
