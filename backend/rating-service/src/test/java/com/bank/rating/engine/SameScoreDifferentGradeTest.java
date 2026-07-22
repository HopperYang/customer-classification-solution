package com.bank.rating.engine;

import com.bank.rating.domain.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BR-009：同一套规则、同一事实 → 总分相同；零售/私行分→等级可不同。
 */
class SameScoreDifferentGradeTest {

    private final DefaultRuleEngine engine = new DefaultRuleEngine(
            new ConditionEvaluator(), new SegmentEvaluator(), new EnumScoreEvaluator(), false);

    @Test
    void sameFacts_sameScore_differentGradeByCustomerType() {
        Rule ageRule = new Rule(
                "rule_age", "rs_unified", CustomerType.BASE, "年龄分段", RuleType.THRESHOLD_RULE,
                100, true, "age",
                List.of(new Segment(25d, 40d, true, false, 15)),
                null, null, null,
                InheritanceMode.INHERIT, null, "BUSINESS", false, null, null);

        ScoreMapping retailMapping = new ScoreMapping("sm_r", CustomerType.RETAIL, List.of(
                new ScoreMappingEntry(0, 9, "R3_HIGH", BigDecimal.valueOf(20_000)),
                new ScoreMappingEntry(10, 20, "R2_MEDIUM", BigDecimal.valueOf(100_000)),
                new ScoreMappingEntry(21, 999, "R1_LOW", BigDecimal.valueOf(500_000))), "R2_MEDIUM");

        ScoreMapping privateMapping = new ScoreMapping("sm_p", CustomerType.PRIVATE, List.of(
                new ScoreMappingEntry(0, 9, "R2_MEDIUM", BigDecimal.valueOf(100_000)),
                new ScoreMappingEntry(10, 20, "R1_LOW", BigDecimal.valueOf(500_000)),
                new ScoreMappingEntry(21, 999, "R1_LOW", BigDecimal.valueOf(500_000))), "R1_LOW");

        RuleSet unified = new RuleSet("rs_unified", CustomerType.BASE, null, 1, "ACTIVE", List.of("rule_age"));
        Map<String, Object> factsMap = Map.of("age", 32);

        RatingResult retail = engine.evaluate(
                new CustomerFacts("C1", CustomerType.RETAIL, factsMap),
                new EffectiveRuleSet(unified, List.of(ageRule), retailMapping));
        RatingResult priv = engine.evaluate(
                new CustomerFacts("C1", CustomerType.PRIVATE, factsMap),
                new EffectiveRuleSet(unified, List.of(ageRule), privateMapping));

        assertEquals(15, retail.totalScore());
        assertEquals(15, priv.totalScore());
        assertEquals("R2_MEDIUM", retail.riskLevel());
        assertEquals("R1_LOW", priv.riskLevel());
        assertEquals(0, retail.transferLimit().compareTo(BigDecimal.valueOf(100_000)));
        assertEquals(0, priv.transferLimit().compareTo(BigDecimal.valueOf(500_000)));
    }
}
