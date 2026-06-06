package com.bank.rating.engine;

import com.bank.rating.domain.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DefaultRuleEngineTest {

    private final DefaultRuleEngine engine = new DefaultRuleEngine(
            new ConditionEvaluator(), new SegmentEvaluator(), new EnumScoreEvaluator(), false);

    @Test
    void evaluatesThresholdAndScoreRules() {
        Rule ageRule = thresholdRule("rule_age", "age", 100, List.of(
                new Segment(0d, 18d, true, false, 5),
                new Segment(18d, 25d, true, false, 10),
                new Segment(25d, 40d, true, false, 20),
                new Segment(40d, 60d, true, false, 15),
                new Segment(60d, null, true, false, 8)));

        Rule comboRule = scoreRule("rule_combo", 200, Map.of(
                "type", "AND",
                "children", List.of(
                        Map.of("type", "COMPARE", "field", "age", "operator", "GT", "value", 25),
                        Map.of("type", "COMPARE", "field", "jobTitle", "operator", "EQ",
                                "value", "GENERAL_MANAGER"))));

        ScoreMapping mapping = new ScoreMapping("m1", CustomerType.RETAIL, List.of(
                new ScoreMappingEntry(0, 30, "R3_HIGH", BigDecimal.valueOf(20_000)),
                new ScoreMappingEntry(31, 60, "R2_MEDIUM", BigDecimal.valueOf(100_000)),
                new ScoreMappingEntry(61, 100, "R1_LOW", BigDecimal.valueOf(500_000))), "R2_MEDIUM");

        EffectiveRuleSet ruleSet = new EffectiveRuleSet(
                new RuleSet("rs1", CustomerType.RETAIL, null, 1, "ACTIVE", List.of()),
                List.of(ageRule, comboRule),
                mapping);

        CustomerFacts facts = new CustomerFacts("C1", CustomerType.RETAIL, Map.of(
                "age", 32,
                "jobTitle", "GENERAL_MANAGER"));

        RatingResult result = engine.evaluate(facts, ruleSet);

        assertEquals(50, result.totalScore());
        assertEquals("R2_MEDIUM", result.riskLevel());
        assertEquals(2, result.ruleHits().size());
    }

    @Test
    void blacklistShortCircuits() {
        Rule blacklist = new Rule(
                "bl1", "rs1", CustomerType.BASE, "黑名单", RuleType.BLACKLIST_RULE, 0, true,
                null, null, null,
                Map.of("type", "COMPARE", "field", "isRegulatoryBlacklist", "operator", "EQ", "value", true),
                Map.of("type", "FORCE_RISK_LEVEL", "riskLevel", "R5_PROHIBITED", "transferLimit", 0,
                        "stopFurtherEvaluation", true),
                null, null, "REGULATORY", true, "监管黑名单", "反洗钱法");

        ScoreMapping mapping = new ScoreMapping("m1", CustomerType.BASE, List.of(
                new ScoreMappingEntry(0, 100, "R5_PROHIBITED", BigDecimal.ZERO)), "R5_PROHIBITED");

        EffectiveRuleSet ruleSet = new EffectiveRuleSet(
                new RuleSet("rs1", CustomerType.BASE, null, 1, "ACTIVE", List.of()),
                List.of(blacklist),
                mapping);

        CustomerFacts facts = new CustomerFacts("C1", CustomerType.BASE,
                Map.of("isRegulatoryBlacklist", true));

        RatingResult result = engine.evaluate(facts, ruleSet);

        assertTrue(result.forcedByBlacklist());
        assertEquals("R5_PROHIBITED", result.riskLevel());
        assertEquals(BigDecimal.ZERO, result.transferLimit());
    }

    @Test
    void evaluatesEnumScoreRule() {
        Rule companyRule = enumScoreRule("rule_company", "companySize", 130, List.of(
                new EnumScore("MEDIUM", 10),
                new EnumScore("LARGE", 14),
                new EnumScore("ENTERPRISE", 16)));

        ScoreMapping mapping = new ScoreMapping("m1", CustomerType.BASE, List.of(
                new ScoreMappingEntry(0, 100, "R1_LOW", BigDecimal.valueOf(500_000))), "R2_MEDIUM");

        EffectiveRuleSet ruleSet = new EffectiveRuleSet(
                new RuleSet("rs1", CustomerType.BASE, null, 1, "ACTIVE", List.of()),
                List.of(companyRule),
                mapping);

        CustomerFacts facts = new CustomerFacts("C1", CustomerType.BASE,
                Map.of("companySize", "ENTERPRISE"));

        RatingResult result = engine.evaluate(facts, ruleSet);

        assertEquals(16, result.totalScore());
        assertTrue(result.ruleHits().get(0).matched());
        assertEquals(16, result.ruleHits().get(0).score());
    }

    private Rule thresholdRule(String id, String field, int priority, List<Segment> segments) {
        return new Rule(id, "rs1", CustomerType.BASE, field, RuleType.THRESHOLD_RULE,
                priority, true, field, segments, null, null, null, null, null,
                "BUSINESS", false, null, null);
    }

    private Rule enumScoreRule(String id, String field, int priority, List<EnumScore> enumScores) {
        return new Rule(id, "rs1", CustomerType.BASE, field, RuleType.ENUM_SCORE_RULE,
                priority, true, field, null, enumScores, null, null, null, null,
                "BUSINESS", false, null, null);
    }

    private Rule scoreRule(String id, int priority, Map<String, Object> condition) {
        return new Rule(id, "rs1", CustomerType.RETAIL, "combo", RuleType.SCORE_RULE,
                priority, true, null, null, null, condition,
                Map.of("type", "ADD_SCORE", "score", 30), InheritanceMode.APPEND, null,
                "BUSINESS", false, null, null);
    }
}
