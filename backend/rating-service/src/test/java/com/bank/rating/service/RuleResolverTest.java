package com.bank.rating.service;

import com.bank.rating.domain.*;
import com.bank.rating.persistence.StrategyStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RuleResolverTest {

    @Mock
    private StrategyStore strategyStore;

    @InjectMocks
    private RuleResolver ruleResolver;

    @Test
    void resolve_usesUnifiedBaseRules_andTypeSpecificScoreMapping() {
        RuleSet baseSet = new RuleSet("ruleset_base", CustomerType.BASE, null, 1, "ACTIVE", List.of("r1"));
        Rule ageRule = new Rule(
                "r1", "ruleset_base", CustomerType.BASE, "年龄", RuleType.THRESHOLD_RULE,
                100, true, "age", List.of(), null, null, null,
                null, null, "BUSINESS", false, null, null);

        ScoreMapping retailMapping = new ScoreMapping("sm_retail", CustomerType.RETAIL, List.of(
                new ScoreMappingEntry(10, 20, "R2_MEDIUM", BigDecimal.valueOf(100_000))), "R2_MEDIUM");
        ScoreMapping privateMapping = new ScoreMapping("sm_private", CustomerType.PRIVATE, List.of(
                new ScoreMappingEntry(10, 20, "R1_LOW", BigDecimal.valueOf(500_000))), "R1_LOW");

        when(strategyStore.getActiveRuleSet(CustomerType.BASE)).thenReturn(baseSet);
        when(strategyStore.getRulesByRuleSetId("ruleset_base")).thenReturn(List.of(ageRule));
        when(strategyStore.getScoreMapping(CustomerType.RETAIL)).thenReturn(retailMapping);
        when(strategyStore.getScoreMapping(CustomerType.PRIVATE)).thenReturn(privateMapping);

        EffectiveRuleSet retail = ruleResolver.resolve(CustomerType.RETAIL);
        EffectiveRuleSet priv = ruleResolver.resolve(CustomerType.PRIVATE);

        assertEquals("ruleset_base", retail.ruleSet().id());
        assertEquals("ruleset_base", priv.ruleSet().id());
        assertEquals(1, retail.rules().size());
        assertEquals(1, priv.rules().size());
        assertEquals("r1", retail.rules().get(0).id());
        assertEquals("r1", priv.rules().get(0).id());
        assertEquals("sm_retail", retail.scoreMapping().id());
        assertEquals("sm_private", priv.scoreMapping().id());

        verify(strategyStore, never()).getActiveRuleSet(CustomerType.RETAIL);
        verify(strategyStore, never()).getActiveRuleSet(CustomerType.PRIVATE);
        verify(strategyStore, times(2)).getActiveRuleSet(CustomerType.BASE);
    }
}
