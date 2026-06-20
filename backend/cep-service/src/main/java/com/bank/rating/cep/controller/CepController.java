package com.bank.rating.cep.controller;

import com.bank.rating.cep.model.*;
import com.bank.rating.cep.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/v1")
public class CepController {

    private final ClassificationCategoryRepository categoryRepo;
    private final FieldSchemaRepository fieldSchemaRepo;
    private final RuleSetRepository ruleSetRepo;
    private final RuleRepository ruleRepo;
    private final ScoreMappingRepository scoreMappingRepo;
    private final RatingRecordRepository ratingRecordRepo;
    private final RiskLevelConfigRepository riskLevelConfigRepo;
    private final RuleRevisionRepository ruleRevisionRepo;

    public CepController(ClassificationCategoryRepository categoryRepo,
                           FieldSchemaRepository fieldSchemaRepo,
                           RuleSetRepository ruleSetRepo,
                           RuleRepository ruleRepo,
                           ScoreMappingRepository scoreMappingRepo,
                           RatingRecordRepository ratingRecordRepo,
                           RiskLevelConfigRepository riskLevelConfigRepo,
                           RuleRevisionRepository ruleRevisionRepo) {
        this.categoryRepo = categoryRepo;
        this.fieldSchemaRepo = fieldSchemaRepo;
        this.ruleSetRepo = ruleSetRepo;
        this.ruleRepo = ruleRepo;
        this.scoreMappingRepo = scoreMappingRepo;
        this.ratingRecordRepo = ratingRecordRepo;
        this.riskLevelConfigRepo = riskLevelConfigRepo;
        this.ruleRevisionRepo = ruleRevisionRepo;
    }

    /** 分类规则列表 — 与 classification-category.json 结构一致 */
    @GetMapping("/classification-categories")
    public List<ClassificationCategoryDocument> classificationCategories(
            @RequestParam(required = false) String ratingInputSetCode,
            @RequestParam(defaultValue = "1") int validStatus) {
        if (ratingInputSetCode != null && !ratingInputSetCode.isBlank()) {
            return categoryRepo.findByRatingInputSetCodeAndValidStatusOrderByRatingInputFieldCodeAsc(
                    ratingInputSetCode, validStatus);
        }
        return categoryRepo.findByValidStatusOrderByRatingInputFieldCodeAsc(validStatus);
    }

    @GetMapping("/classification-categories/{fieldCode}")
    public ClassificationCategoryDocument classificationCategory(
            @PathVariable String fieldCode,
            @RequestParam String ratingInputSetCode) {
        return categoryRepo.findByRatingInputSetCodeAndRatingInputFieldCode(ratingInputSetCode, fieldCode)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "规则不存在: " + ratingInputSetCode + "/" + fieldCode));
    }

    @PutMapping("/classification-categories/{fieldCode}")
    public ClassificationCategoryDocument updateClassificationCategory(
            @PathVariable String fieldCode,
            @RequestParam String ratingInputSetCode,
            @RequestBody ClassificationCategoryDocument body) {
        ClassificationCategoryDocument existing = categoryRepo
                .findByRatingInputSetCodeAndRatingInputFieldCode(ratingInputSetCode, fieldCode)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!ratingInputSetCode.equals(body.getRatingInputSetCode())
                || !fieldCode.equals(body.getRatingInputFieldCode())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "规则集或字段编码不可修改");
        }
        body.setId(existing.getId());
        return categoryRepo.save(body);
    }

    @GetMapping("/field-schemas")
    public List<FieldSchemaDocument> fieldSchemas() {
        return fieldSchemaRepo.findAll();
    }

    @GetMapping("/field-schemas/{fieldKey}")
    public FieldSchemaDocument fieldSchema(@PathVariable String fieldKey) {
        return fieldSchemaRepo.findById(fieldKey)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "字段不存在: " + fieldKey));
    }

    @PostMapping("/field-schemas")
    public FieldSchemaDocument createFieldSchema(@RequestBody FieldSchemaDocument schema) {
        if (schema.getFieldKey() == null || schema.getFieldKey().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "fieldKey 不能为空");
        }
        if (fieldSchemaRepo.existsById(schema.getFieldKey())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "字段 Key 已存在: " + schema.getFieldKey());
        }
        validateFieldSchema(schema);
        return fieldSchemaRepo.save(schema);
    }

    @PutMapping("/field-schemas/{fieldKey}")
    public FieldSchemaDocument updateFieldSchema(@PathVariable String fieldKey,
                                                 @RequestBody FieldSchemaDocument schema) {
        if (!fieldSchemaRepo.existsById(fieldKey)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "字段不存在: " + fieldKey);
        }
        if (!fieldKey.equals(schema.getFieldKey())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "fieldKey 不可修改");
        }
        validateFieldSchema(schema);
        return fieldSchemaRepo.save(schema);
    }

    private void validateFieldSchema(FieldSchemaDocument schema) {
        if (schema.getDisplayName() == null || schema.getDisplayName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "displayName 不能为空");
        }
        if (schema.getDataType() == null || schema.getDataType().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "dataType 不能为空");
        }
        if (schema.getOperators() == null || schema.getOperators().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "operators 不能为空");
        }
        if ("ENUM".equals(schema.getDataType())
                && (schema.getEnumValues() == null || schema.getEnumValues().isEmpty())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ENUM 类型须配置 enumValues");
        }
    }

    @GetMapping("/rulesets")
    public List<RuleSetDocument> ruleSets(
            @RequestParam String customerType,
            @RequestParam(defaultValue = "ACTIVE") String status) {
        return ruleSetRepo.findByCustomerTypeAndStatus(customerType, status);
    }

    @GetMapping("/rulesets/{id}")
    public RuleSetDocument ruleSet(@PathVariable String id) {
        return ruleSetRepo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @GetMapping("/rulesets/{id}/rules")
    public List<RuleDocument> rulesByRuleSet(@PathVariable String id) {
        RuleSetDocument ruleSet = ruleSet(id);
        if (ruleSet.getRuleIds() == null || ruleSet.getRuleIds().isEmpty()) {
            return List.of();
        }
        return ruleRepo.findByIdIn(ruleSet.getRuleIds());
    }

    @GetMapping("/rules/{ruleId}")
    public RuleDocument rule(@PathVariable String ruleId) {
        return ruleRepo.findById(ruleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping("/rules")
    public RuleDocument createRule(@RequestBody RuleDocument rule) {
        if (rule.getId() == null) {
            rule.setId("rule_" + UUID.randomUUID().toString().substring(0, 8));
        }
        return ruleRepo.save(rule);
    }

    @PutMapping("/rules/{ruleId}")
    public RuleDocument updateRule(@PathVariable String ruleId, @RequestBody RuleDocument rule) {
        RuleDocument existing = ruleRepo.findById(ruleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (existing.isLocked() || "REGULATORY".equals(existing.getRuleCategory())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "监管规则不允许修改: " + ruleId);
        }
        rule.setId(ruleId);
        rule.setLocked(false);
        if (rule.getRuleCategory() == null) {
            rule.setRuleCategory("BUSINESS");
        }
        return ruleRepo.save(rule);
    }

    @GetMapping("/rules/{ruleId}/revisions")
    public List<RuleRevisionDocument> ruleRevisions(@PathVariable String ruleId) {
        return ruleRevisionRepo.findByRuleIdOrderByRevisionNumberDesc(ruleId);
    }

    @GetMapping("/rules/revisions/{revisionId}")
    public RuleRevisionDocument ruleRevision(@PathVariable String revisionId) {
        return ruleRevisionRepo.findById(revisionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping("/rules/{ruleId}/revisions")
    public RuleRevisionDocument createRuleRevision(@PathVariable String ruleId,
                                                   @RequestBody Map<String, Object> body) {
        RuleDocument rule = ruleRepo.findById(ruleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        int nextRevision = ruleRevisionRepo.findFirstByRuleIdOrderByRevisionNumberDesc(ruleId)
                .map(doc -> doc.getRevisionNumber() + 1)
                .orElse(1);

        RuleRevisionDocument doc = new RuleRevisionDocument();
        doc.setId("rule_rev_" + UUID.randomUUID().toString().substring(0, 8));
        doc.setRuleId(ruleId);
        doc.setRevisionNumber(nextRevision);
        doc.setChangedAt(Instant.now());
        doc.setChangedBy((String) body.getOrDefault("changedBy", "system"));
        doc.setChangeCount(body.get("changeCount") instanceof Number n ? n.intValue() : 0);
        doc.setSummary((String) body.get("summary"));
        doc.setSnapshotBefore(castMap(body.get("snapshotBefore")));
        doc.setSnapshotAfter(castMap(body.get("snapshotAfter")));
        doc.setChanges(castList(body.get("changes")));

        if (doc.getSnapshotBefore().isEmpty()) {
            doc.setSnapshotBefore(ruleToMap(rule));
        }
        return ruleRevisionRepo.save(doc);
    }

    private Map<String, Object> ruleToMap(RuleDocument rule) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", rule.getId());
        map.put("ruleSetId", rule.getRuleSetId());
        map.put("customerType", rule.getCustomerType());
        map.put("name", rule.getName());
        map.put("ruleType", rule.getRuleType());
        map.put("priority", rule.getPriority());
        map.put("enabled", rule.isEnabled());
        map.put("field", rule.getField());
        map.put("segments", rule.getSegments());
        map.put("enumScores", rule.getEnumScores());
        map.put("condition", rule.getCondition());
        map.put("action", rule.getAction());
        map.put("inheritanceMode", rule.getInheritanceMode());
        map.put("baseRuleId", rule.getBaseRuleId());
        map.put("ruleCategory", rule.getRuleCategory());
        map.put("locked", rule.isLocked());
        map.put("description", rule.getDescription());
        map.put("regulationRef", rule.getRegulationRef());
        return map;
    }

    @GetMapping("/risk-level-configs")
    public List<RiskLevelConfigDocument> riskLevelConfigs() {
        return riskLevelConfigRepo.findAllByOrderBySortOrderAsc();
    }

    @GetMapping("/score-mappings")
    public ScoreMappingDocument scoreMapping(
            @RequestParam String customerType,
            @RequestParam(defaultValue = "ACTIVE") String status) {
        return scoreMappingRepo.findFirstByCustomerTypeAndStatusOrderByIdDesc(customerType, status)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PutMapping("/score-mappings/{id}")
    public ScoreMappingDocument updateScoreMapping(@PathVariable String id,
                                                    @RequestBody ScoreMappingDocument mapping) {
        mapping.setId(id);
        return scoreMappingRepo.save(mapping);
    }

    @PostMapping("/rating-records")
    public Map<String, Object> saveRatingRecord(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody Map<String, Object> body) {
        String requestId = idempotencyKey != null ? idempotencyKey : (String) body.get("requestId");
        if (requestId != null) {
            Optional<RatingRecordDocument> existing = ratingRecordRepo.findByRequestId(requestId);
            if (existing.isPresent()) {
                return Map.of(
                        "recordId", existing.get().getId(),
                        "status", "SAVED",
                        "savedAt", existing.get().getCreatedAt());
            }
        }

        RatingRecordDocument doc = new RatingRecordDocument();
        doc.setId("cep-rating-" + UUID.randomUUID().toString().substring(0, 8));
        doc.setRequestId(requestId);
        doc.setCustomerId((String) body.get("customerId"));
        doc.setCustomerType((String) body.get("customerType"));
        doc.setEvaluatedAt(parseInstant(body.get("evaluatedAt")));
        doc.setRuleSetId((String) body.get("ruleSetId"));
        doc.setRuleSetVersion(body.get("ruleSetVersion") instanceof Number n ? n.intValue() : 0);
        doc.setSummary(castMap(body.get("summary")));
        doc.setFactsSnapshot(castMap(body.get("factsSnapshot")));
        doc.setRuleHits(castList(body.get("ruleHits")));
        doc.setSource((String) body.getOrDefault("source", "rating-service"));
        doc.setCreatedAt(Instant.now());
        ratingRecordRepo.save(doc);

        return Map.of("recordId", doc.getId(), "status", "SAVED", "savedAt", doc.getCreatedAt());
    }

    @GetMapping("/rating-records")
    public List<RatingRecordDocument> ratingHistory(@RequestParam String customerId) {
        return ratingRecordRepo.findByCustomerIdOrderByEvaluatedAtDesc(customerId);
    }

    @GetMapping("/rating-records/{recordId}")
    public RatingRecordDocument ratingRecord(@PathVariable String recordId) {
        return ratingRecordRepo.findById(recordId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> castMap(Object value) {
        if (value instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        return Map.of();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> castList(Object value) {
        if (value instanceof List<?> list) {
            return (List<Map<String, Object>>) list;
        }
        return List.of();
    }

    private Instant parseInstant(Object value) {
        if (value == null) {
            return Instant.now();
        }
        return Instant.parse(value.toString());
    }
}
