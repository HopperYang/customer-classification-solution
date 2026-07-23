package com.bank.rating.engine;

import com.bank.rating.domain.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CompositeScoreRuleTest {

    private final DefaultRuleEngine engine = new DefaultRuleEngine(
            new ConditionEvaluator(), new SegmentEvaluator(), new EnumScoreEvaluator(), false);

    @Test
    void hitsFirstMatchingAgeJobComboRow() {
        Rule combo = ageJobComboRule();
        ScoreMapping mapping = new ScoreMapping("m1", CustomerType.RETAIL, List.of(
                new ScoreMappingEntry(0, 100, "R2_MEDIUM", BigDecimal.valueOf(100_000))), "R2_MEDIUM");
        EffectiveRuleSet ruleSet = new EffectiveRuleSet(
                new RuleSet("rs1", CustomerType.RETAIL, null, 1, "ACTIVE", List.of()),
                List.of(combo),
                mapping);

        RatingResult youngStudent = engine.evaluate(
                new CustomerFacts("C1", CustomerType.RETAIL, Map.of("age", 20, "jobTitle", "STUDENT")),
                ruleSet);
        assertEquals(-3, youngStudent.totalScore());
        assertTrue(youngStudent.ruleHits().get(0).matched());
        assertTrue(youngStudent.ruleHits().get(0).description().contains("青年学生"));

        RatingResult manager = engine.evaluate(
                new CustomerFacts("C2", CustomerType.RETAIL,
                        Map.of("age", 35, "jobTitle", "GENERAL_MANAGER")),
                ruleSet);
        assertEquals(8, manager.totalScore());

        RatingResult noHit = engine.evaluate(
                new CustomerFacts("C3", CustomerType.RETAIL, Map.of("age", 35, "jobTitle", "EMPLOYEE")),
                ruleSet);
        assertEquals(0, noHit.totalScore());
        assertTrue(noHit.ruleHits().isEmpty()
                || noHit.ruleHits().stream().noneMatch(RuleHit::matched));
    }

    private Rule ageJobComboRule() {
        return new Rule(
                "rule_age_job_combo", "rs1", CustomerType.BASE, "年龄×职业",
                RuleType.COMPOSITE_SCORE_RULE, 10, true, null, null, null,
                Map.of(
                        "type", "COMPOSITE_ROWS",
                        "rows", List.of(
                                Map.of(
                                        "label", "青年学生",
                                        "score", -3,
                                        "clauses", List.of(
                                                Map.of("field", "age", "operator", "BETWEEN",
                                                        "value", List.of(18, 25)),
                                                Map.of("field", "jobTitle", "operator", "EQ",
                                                        "value", "STUDENT"))),
                                Map.of(
                                        "label", "壮年管理层",
                                        "score", 8,
                                        "clauses", List.of(
                                                Map.of("field", "age", "operator", "BETWEEN",
                                                        "value", List.of(26, 45)),
                                                Map.of("field", "jobTitle", "operator", "IN",
                                                        "value", List.of("GENERAL_MANAGER", "DIRECTOR")))))),
                Map.of("type", "ADD_SCORE"),
                null, null, "BUSINESS", false, "组合条件", null);
    }
}
