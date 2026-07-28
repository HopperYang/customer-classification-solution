package com.bank.rating.engine;

import com.bank.rating.domain.EnumScore;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EnumScoreEvaluatorTest {

    private final EnumScoreEvaluator evaluator = new EnumScoreEvaluator();

    private final List<EnumScore> scores = List.of(
            new EnumScore("gmail.com", 1),
            new EnumScore("qq.com", 2),
            new EnumScore(EnumScore.DEFAULT_VALUE, 9));

    @Test
    void exactMatchWinsOverDefault() {
        assertEquals(1, evaluator.evaluate("gmail.com", scores));
        assertTrue(evaluator.hasMatch("gmail.com", scores));
        assertTrue(evaluator.describeMatch("gmail.com", scores, "域名").contains("1 分"));
    }

    @Test
    void unmatchedUsesDefaultOther() {
        assertEquals(9, evaluator.evaluate("outlook.com", scores));
        assertTrue(evaluator.hasMatch("outlook.com", scores));
        assertTrue(evaluator.describeMatch("outlook.com", scores, "域名").contains("其他（默认）"));
    }

    @Test
    void withoutDefaultReturnsZero() {
        List<EnumScore> noDefault = List.of(new EnumScore("gmail.com", 1));
        assertEquals(0, evaluator.evaluate("outlook.com", noDefault));
        assertFalse(evaluator.hasMatch("outlook.com", noDefault));
    }
}
