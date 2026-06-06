package com.bank.rating.service;

import com.bank.rating.api.dto.RatingRequest;
import com.bank.rating.api.dto.RatingResponse;
import com.bank.rating.domain.*;
import com.bank.rating.engine.RuleEngine;
import com.bank.rating.infrastructure.cep.CepClient;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;

@Service
public class RatingService {

    private final RuleResolver ruleResolver;
    private final RuleEngine ruleEngine;
    private final CepClient cepClient;

    public RatingService(RuleResolver ruleResolver, RuleEngine ruleEngine, CepClient cepClient) {
        this.ruleResolver = ruleResolver;
        this.ruleEngine = ruleEngine;
        this.cepClient = cepClient;
    }

    public RatingResponse evaluate(RatingRequest request, boolean persist) {
        CustomerType type = CustomerType.fromString(request.customerType());
        CustomerFacts facts = new CustomerFacts(request.customerId(), type, request.facts());

        EffectiveRuleSet ruleSet = ruleResolver.resolve(type);
        RatingResult result = ruleEngine.evaluate(facts, ruleSet);

        String cepRecordId = null;
        if (persist) {
            cepRecordId = cepClient.saveRatingRecord(buildCepRecord(request, result), request.requestId());
        }

        return RatingResponse.from(request, result, cepRecordId);
    }

    private Map<String, Object> buildCepRecord(RatingRequest request, RatingResult result) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("requestId", request.requestId());
        record.put("customerId", request.customerId());
        record.put("customerType", request.customerType());
        record.put("evaluatedAt", Instant.now().toString());
        record.put("ruleSetId", result.ruleSetId());
        record.put("ruleSetVersion", result.ruleSetVersion());
        record.put("summary", Map.of(
                "totalScore", result.totalScore(),
                "riskLevel", result.riskLevel(),
                "transferLimit", result.transferLimit(),
                "forcedByBlacklist", result.forcedByBlacklist()));
        record.put("factsSnapshot", request.facts());
        record.put("ruleHits", result.ruleHits().stream().map(this::toHitMap).toList());
        record.put("source", "rating-service");
        return record;
    }

    private Map<String, Object> toHitMap(RuleHit hit) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("ruleId", hit.ruleId());
        map.put("ruleName", hit.ruleName());
        map.put("ruleType", hit.ruleType().name());
        map.put("priority", hit.priority());
        map.put("matched", hit.matched());
        map.put("score", hit.score());
        map.put("riskLevelOverride", hit.riskLevelOverride());
        map.put("description", hit.description());
        return map;
    }
}
