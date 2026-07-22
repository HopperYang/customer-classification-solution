package com.bank.rating.engine;

import com.bank.rating.domain.*;
import com.bank.rating.service.CustomerFactEnricher;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EmailDomainScoreTest {

    private final CustomerFactEnricher enricher = new CustomerFactEnricher();
    private final DefaultRuleEngine engine = new DefaultRuleEngine(
            new ConditionEvaluator(), new SegmentEvaluator(), new EnumScoreEvaluator(), false);

    @Test
    void scoresByDomainTable() {
        Rule rule = emailDomainRule(List.of(
                new EnumScore("gmail.com", 1),
                new EnumScore("163.com", 2),
                new EnumScore("qq.com", 2),
                new EnumScore("microsoft.com", 0)));
        EffectiveRuleSet set = ruleSet(rule);

        assertEquals(1, scoreOf("a@gmail.com", set));
        assertEquals(2, scoreOf("b@163.com", set));
        assertEquals(2, scoreOf("c@QQ.COM", set));
        assertEquals(0, scoreOf("d@microsoft.com", set));
        assertEquals(0, scoreOf("e@unknown.example", set));
    }

    private int scoreOf(String email, EffectiveRuleSet set) {
        Map<String, Object> facts = enricher.enrich(Map.of("email", email));
        return engine.evaluate(new CustomerFacts("c1", CustomerType.RETAIL, facts), set)
                .totalScore();
    }

    private static Rule emailDomainRule(List<EnumScore> scores) {
        return new Rule(
                "rule_email_domain", "rs", CustomerType.BASE, "邮箱域名得分",
                RuleType.ENUM_SCORE_RULE, 1, true, "emailDomain",
                null, scores, null, null, InheritanceMode.INHERIT, null, "BUSINESS", false, null, null);
    }

    private static EffectiveRuleSet ruleSet(Rule rule) {
        ScoreMapping mapping = new ScoreMapping(
                "m", CustomerType.RETAIL,
                List.of(new ScoreMappingEntry(0, 999, "R2_MEDIUM", BigDecimal.TEN)),
                "R2_MEDIUM");
        RuleSet rs = new RuleSet("rs", CustomerType.BASE, null, 1, "ACTIVE", List.of(rule.id()));
        return new EffectiveRuleSet(rs, List.of(rule), mapping);
    }
}
