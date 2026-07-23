package com.bank.rating.api;

import com.bank.rating.api.dto.ChangeRequestDto;
import com.bank.rating.api.dto.ValidateRulesRequest;
import com.bank.rating.api.dto.ValidationResultDto;
import com.bank.rating.api.dto.RuleRevisionCompareDto;
import com.bank.rating.api.dto.RuleRevisionDetailDto;
import com.bank.rating.api.dto.RuleRevisionSummaryDto;
import com.bank.rating.domain.*;
import com.bank.rating.security.RatingAuthorities;
import com.bank.rating.service.ChangeRequestService;
import com.bank.rating.service.RuleManagementService;
import com.bank.rating.service.RuleValidationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class RuleController {

    private final RuleManagementService ruleManagementService;
    private final RuleValidationService ruleValidationService;
    private final ChangeRequestService changeRequestService;

    public RuleController(RuleManagementService ruleManagementService,
                          RuleValidationService ruleValidationService,
                          ChangeRequestService changeRequestService) {
        this.ruleManagementService = ruleManagementService;
        this.ruleValidationService = ruleValidationService;
        this.changeRequestService = changeRequestService;
    }

    @GetMapping("/field-schemas")
    public List<FieldSchema> fieldSchemas() {
        return ruleManagementService.getFieldSchemas();
    }

    @GetMapping("/rulesets/{type}/effective")
    public EffectiveRuleSet effectiveRules(@PathVariable String type) {
        return ruleManagementService.getEffectiveRules(CustomerType.fromString(type));
    }

    @PostMapping("/v1/rules/validate")
    public ValidationResultDto validate(@RequestBody ValidateRulesRequest request) {
        CustomerType type = CustomerType.fromString(request.customerType());
        return ruleValidationService.validate(request.rules(), type);
    }

    @GetMapping("/risk-level-configs")
    public List<RiskLevelConfig> riskLevelConfigs() {
        return ruleManagementService.getRiskLevelConfigs();
    }

    @PutMapping("/rules/{id}")
    @PreAuthorize("hasAuthority('" + RatingAuthorities.MAKER + "')")
    public ResponseEntity<ChangeRequestDto> updateRule(@PathVariable String id, @RequestBody Rule rule) {
        Rule updated = new Rule(
                id,
                rule.ruleSetId(),
                rule.customerType(),
                rule.name(),
                rule.ruleType(),
                rule.priority(),
                rule.enabled(),
                rule.field(),
                rule.segments(),
                rule.enumScores(),
                rule.condition(),
                rule.action(),
                rule.inheritanceMode(),
                rule.baseRuleId(),
                rule.ruleCategory(),
                rule.locked(),
                rule.description(),
                rule.regulationRef());
        ChangeRequestDto changeRequest = changeRequestService.createAndSubmitRuleUpdate(id, updated);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(changeRequest);
    }

    @PostMapping("/rules")
    @PreAuthorize("hasAuthority('" + RatingAuthorities.MAKER + "')")
    public Rule createRule(@RequestBody Rule rule) {
        return ruleManagementService.createRule(rule);
    }

    @GetMapping("/rating/history")
    public List<Map<String, Object>> history(@RequestParam String customerId) {
        return ruleManagementService.getRatingHistory(customerId);
    }

    @GetMapping("/rules/{id}/revisions")
    public List<RuleRevisionSummaryDto> ruleRevisions(@PathVariable String id) {
        return ruleManagementService.getRuleRevisions(id);
    }

    @GetMapping("/rules/revisions/compare")
    public RuleRevisionCompareDto compareRevisions(
            @RequestParam String from,
            @RequestParam String to) {
        return ruleManagementService.compareRevisions(from, to);
    }

    @GetMapping("/rules/revisions/{revisionId}")
    public RuleRevisionDetailDto ruleRevision(@PathVariable String revisionId) {
        return ruleManagementService.getRuleRevision(revisionId);
    }
}
