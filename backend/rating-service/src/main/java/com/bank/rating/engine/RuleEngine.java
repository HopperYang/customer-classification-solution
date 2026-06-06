package com.bank.rating.engine;

import com.bank.rating.domain.CustomerFacts;
import com.bank.rating.domain.EffectiveRuleSet;
import com.bank.rating.domain.RatingResult;

public interface RuleEngine {

    RatingResult evaluate(CustomerFacts facts, EffectiveRuleSet ruleSet);
}
