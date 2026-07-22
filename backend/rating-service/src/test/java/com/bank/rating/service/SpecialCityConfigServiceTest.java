package com.bank.rating.service;

import com.bank.rating.api.dto.ChangeRequestDto;
import com.bank.rating.domain.*;
import com.bank.rating.persistence.StrategyStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SpecialCityConfigServiceTest {

    @Mock
    private StrategyStore strategyStore;

    @Mock
    private ChangeRequestService changeRequestService;

    @InjectMocks
    private SpecialCityConfigService service;

    @Test
    void get_readsCityListAndForceGradeFromRule() {
        when(strategyStore.getRule(SpecialCityConfigService.SPECIAL_CITY_RULE_ID))
                .thenReturn(sampleRule(List.of("6501", "5401"), "R3_HIGH"));

        SpecialCityForceConfig cfg = service.get();

        assertEquals(List.of("6501", "5401"), cfg.cityCodes());
        assertEquals("R3_HIGH", cfg.riskLevel());
        assertTrue(cfg.stopFurtherEvaluation());
        assertTrue(cfg.enabled());
    }

    @Test
    void submitUpdate_buildsProposedRuleAndDelegatesToChangeRequest() {
        when(strategyStore.getRule(SpecialCityConfigService.SPECIAL_CITY_RULE_ID))
                .thenReturn(sampleRule(List.of("6501"), "R3_HIGH"));
        when(changeRequestService.createAndSubmitRuleUpdate(eq(SpecialCityConfigService.SPECIAL_CITY_RULE_ID),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn(new ChangeRequestDto(
                        "cr1", ChangeRequestType.RULE_UPDATE, ChangeTargetType.RULE,
                        SpecialCityConfigService.SPECIAL_CITY_RULE_ID,
                        ChangeRequestStatus.PENDING_REVIEW, "更新", null,
                        null, null, null, null, null, null, null, null, null));

        SpecialCityForceConfig request = new SpecialCityForceConfig(
                SpecialCityConfigService.SPECIAL_CITY_RULE_ID,
                List.of(" 1101 ", "1101", "4401"),
                "R2_MEDIUM",
                true,
                true,
                "特殊开户城市强制等级",
                "更新名单");

        service.submitUpdate(request);

        ArgumentCaptor<Rule> captor = ArgumentCaptor.forClass(Rule.class);
        verify(changeRequestService).createAndSubmitRuleUpdate(
                eq(SpecialCityConfigService.SPECIAL_CITY_RULE_ID), captor.capture());
        Rule proposed = captor.getValue();
        assertEquals(List.of("1101", "4401"), proposed.condition().get("value"));
        assertEquals("R2_MEDIUM", proposed.action().get("riskLevel"));
        assertEquals(true, proposed.action().get("stopFurtherEvaluation"));
    }

    @Test
    void submitUpdate_rejectsEmptyCityList() {
        when(strategyStore.getRule(SpecialCityConfigService.SPECIAL_CITY_RULE_ID))
                .thenReturn(sampleRule(List.of("6501"), "R3_HIGH"));

        assertThrows(IllegalArgumentException.class, () ->
                service.submitUpdate(new SpecialCityForceConfig(
                        SpecialCityConfigService.SPECIAL_CITY_RULE_ID,
                        List.of("  ", ""),
                        "R3_HIGH",
                        true,
                        true,
                        null,
                        null)));
    }

    private static Rule sampleRule(List<String> cities, String riskLevel) {
        return new Rule(
                SpecialCityConfigService.SPECIAL_CITY_RULE_ID,
                "rs_base",
                CustomerType.BASE,
                "特殊开户城市强制等级",
                RuleType.BLACKLIST_RULE,
                5,
                true,
                null,
                null,
                null,
                Map.of("type", "COMPARE", "field", "accountOpenCity", "operator", "IN", "value", cities),
                Map.of("type", "FORCE_RISK_LEVEL", "riskLevel", riskLevel, "stopFurtherEvaluation", true),
                InheritanceMode.INHERIT,
                null,
                "BUSINESS",
                false,
                "desc",
                null);
    }
}
