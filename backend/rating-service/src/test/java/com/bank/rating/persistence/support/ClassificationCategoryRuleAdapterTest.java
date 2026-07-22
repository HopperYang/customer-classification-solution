package com.bank.rating.persistence.support;

import com.bank.rating.persistence.model.RuleDocument;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ClassificationCategoryRuleAdapterTest {

    @Test
    void localRegulationCheck_isBusinessEditableNotRegulatoryLocked() {
        var category = new com.bank.rating.persistence.model.ClassificationCategoryDocument();
        category.setRatingInputSetCode("AO");
        category.setRatingInputFieldCode("LOCAL_REGULATION_CHECK");
        category.setRatingInputFieldChinese("命中地方监管黄码/可疑名单");
        category.setRatingInputFieldEnglish("Local Regulation");
        category.setValidStatus(1);
        category.setRatingInputSegmentations(List.of());

        List<RuleDocument> rules = ClassificationCategoryRuleAdapter.toRules(List.of(category), "ruleset_ao_active");
        assertEquals(1, rules.size());
        RuleDocument rule = rules.get(0);
        assertEquals("BUSINESS", rule.getRuleCategory());
        assertFalse(rule.isLocked());
        assertEquals("BLACKLIST_RULE", rule.getRuleType());
        assertEquals("涉及", rule.getCondition().get("value"));
        assertEquals(true, rule.getAction().get("stopFurtherEvaluation"));
    }
}
