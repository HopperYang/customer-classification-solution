package com.bank.rating.persistence;

import com.bank.rating.api.ConflictException;
import com.bank.rating.api.ForbiddenException;
import com.bank.rating.domain.*;
import com.bank.rating.persistence.model.*;
import com.bank.rating.persistence.repository.*;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

/**
 * 本服务内策略/规则持久化，替代原 CepClient HTTP 调用。
 */
@Service
public class StrategyStore {

    private final FieldSchemaRepository fieldSchemaRepo;
    private final RuleSetRepository ruleSetRepo;
    private final RuleRepository ruleRepo;
    private final ScoreMappingRepository scoreMappingRepo;
    private final RatingRecordRepository ratingRecordRepo;
    private final RiskLevelConfigRepository riskLevelConfigRepo;
    private final RuleRevisionRepository ruleRevisionRepo;

    public StrategyStore(FieldSchemaRepository fieldSchemaRepo,
                         RuleSetRepository ruleSetRepo,
                         RuleRepository ruleRepo,
                         ScoreMappingRepository scoreMappingRepo,
                         RatingRecordRepository ratingRecordRepo,
                         RiskLevelConfigRepository riskLevelConfigRepo,
                         RuleRevisionRepository ruleRevisionRepo) {
        this.fieldSchemaRepo = fieldSchemaRepo;
        this.ruleSetRepo = ruleSetRepo;
        this.ruleRepo = ruleRepo;
        this.scoreMappingRepo = scoreMappingRepo;
        this.ratingRecordRepo = ratingRecordRepo;
        this.riskLevelConfigRepo = riskLevelConfigRepo;
        this.ruleRevisionRepo = ruleRevisionRepo;
    }

    public List<FieldSchema> getFieldSchemas() {
        return fieldSchemaRepo.findAll().stream().map(this::toFieldSchema).toList();
    }

    public boolean fieldSchemaExists(String fieldKey) {
        return fieldSchemaRepo.existsById(fieldKey);
    }

    public FieldSchema createFieldSchema(FieldSchema schema) {
        return toFieldSchema(fieldSchemaRepo.save(toFieldSchemaDocument(schema)));
    }

    public FieldSchema updateFieldSchema(FieldSchema schema) {
        return toFieldSchema(fieldSchemaRepo.save(toFieldSchemaDocument(schema)));
    }

    public RuleSet getActiveRuleSet(CustomerType type) {
        List<RuleSetDocument> sets = ruleSetRepo.findByCustomerTypeAndStatus(type.name(), "ACTIVE");
        if (sets.isEmpty()) {
            throw new IllegalArgumentException("No active ruleset for " + type);
        }
        return toRuleSet(sets.get(0));
    }

    public List<Rule> getRulesByRuleSetId(String ruleSetId) {
        RuleSetDocument ruleSet = ruleSetRepo.findById(ruleSetId)
                .orElseThrow(() -> new IllegalArgumentException("规则集不存在: " + ruleSetId));
        if (ruleSet.getRuleIds() == null || ruleSet.getRuleIds().isEmpty()) {
            return List.of();
        }
        return ruleRepo.findByIdIn(ruleSet.getRuleIds()).stream().map(this::toRule).toList();
    }

    public Rule getRule(String ruleId) {
        return ruleRepo.findById(ruleId)
                .map(this::toRule)
                .orElseThrow(() -> new IllegalArgumentException("规则不存在: " + ruleId));
    }

    public Rule updateRule(Rule rule) {
        RuleDocument existing = ruleRepo.findById(rule.id())
                .orElseThrow(() -> new IllegalArgumentException("规则不存在: " + rule.id()));
        RuleDocument doc = toRuleDocument(rule);
        doc.setConfigVersion(existing.getConfigVersion() <= 0 ? 1 : existing.getConfigVersion());
        doc.setLastChangeRequestId(existing.getLastChangeRequestId());
        doc.setEffectiveFrom(existing.getEffectiveFrom());
        doc.setEffectiveBy(existing.getEffectiveBy());
        // 保留分类；locked 仅作展示标记，不再阻止本系统修改
        if (doc.getRuleCategory() == null) {
            doc.setRuleCategory(existing.getRuleCategory() != null ? existing.getRuleCategory() : "BUSINESS");
        }
        return toRule(ruleRepo.save(doc));
    }

    /** 新建规则并挂入对应规则集（Demo 直接生效；后续可改走 RULE_CREATE）。 */
    public Rule createRule(Rule rule) {
        if (rule.id() == null || rule.id().isBlank()) {
            throw new IllegalArgumentException("规则 ID 不能为空");
        }
        if (ruleRepo.existsById(rule.id())) {
            throw new IllegalArgumentException("规则已存在: " + rule.id());
        }
        String ruleSetId = rule.ruleSetId();
        if (ruleSetId == null || ruleSetId.isBlank()) {
            throw new IllegalArgumentException("ruleSetId 不能为空");
        }
        RuleSetDocument ruleSet = ruleSetRepo.findById(ruleSetId)
                .orElseThrow(() -> new IllegalArgumentException("规则集不存在: " + ruleSetId));
        RuleDocument doc = toRuleDocument(rule);
        doc.setConfigVersion(1);
        if (doc.getRuleCategory() == null) {
            doc.setRuleCategory("BUSINESS");
        }
        Rule saved = toRule(ruleRepo.save(doc));
        List<String> ids = new ArrayList<>(ruleSet.getRuleIds() != null ? ruleSet.getRuleIds() : List.of());
        if (!ids.contains(saved.id())) {
            ids.add(saved.id());
            ruleSet.setRuleIds(ids);
            ruleSetRepo.save(ruleSet);
        }
        return saved;
    }

    public int getRuleConfigVersion(String ruleId) {
        return ruleRepo.findById(ruleId)
                .map(doc -> doc.getConfigVersion() <= 0 ? 1 : doc.getConfigVersion())
                .orElseThrow(() -> new IllegalArgumentException("规则不存在: " + ruleId));
    }

    public Rule applyApprovedRuleChange(Rule rule, int baseVersion, String changeRequestId, String effectiveBy) {
        RuleDocument existing = ruleRepo.findById(rule.id())
                .orElseThrow(() -> new IllegalArgumentException("规则不存在: " + rule.id()));
        int currentVersion = existing.getConfigVersion() <= 0 ? 1 : existing.getConfigVersion();
        if (currentVersion != baseVersion) {
            throw new ConflictException("目标已被其他变更生效，请基于最新版本重新发起");
        }
        RuleDocument doc = toRuleDocument(rule);
        doc.setConfigVersion(baseVersion + 1);
        doc.setLastChangeRequestId(changeRequestId);
        doc.setEffectiveFrom(Instant.now());
        doc.setEffectiveBy(effectiveBy);
        if (doc.getRuleCategory() == null) {
            doc.setRuleCategory(existing.getRuleCategory() != null ? existing.getRuleCategory() : "BUSINESS");
        }
        return toRule(ruleRepo.save(doc));
    }

    public ScoreMapping getScoreMapping(CustomerType type) {
        ScoreMappingDocument doc = scoreMappingRepo
                .findFirstByCustomerTypeAndStatusOrderByIdDesc(type.name(), "ACTIVE")
                .orElseThrow(() -> new IllegalArgumentException("Score mapping not found for " + type));
        return toScoreMapping(doc);
    }

    public List<ScoreMapping> listScoreMappings() {
        return scoreMappingRepo.findAll().stream()
                .filter(doc -> "ACTIVE".equals(doc.getStatus()))
                .map(this::toScoreMapping)
                .toList();
    }

    public ScoreMapping saveScoreMapping(ScoreMapping mapping) {
        ScoreMappingDocument doc = scoreMappingRepo.findById(mapping.id())
                .orElseGet(ScoreMappingDocument::new);
        doc.setId(mapping.id());
        doc.setCustomerType(mapping.customerType().name());
        doc.setStatus("ACTIVE");
        doc.setDefaultRiskLevel(mapping.defaultRiskLevel());
        doc.setMappings(mapping.mappings().stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("minScore", e.minScore());
            m.put("maxScore", e.maxScore());
            m.put("riskLevel", e.riskLevel());
            m.put("transferLimit", e.transferLimit());
            return m;
        }).toList());
        return toScoreMapping(scoreMappingRepo.save(doc));
    }

    public RiskLevelConfig saveRiskLevelConfig(RiskLevelConfig config) {
        RiskLevelConfigDocument doc = riskLevelConfigRepo.findById(config.riskLevel())
                .orElseGet(RiskLevelConfigDocument::new);
        if (doc.isRegulatoryLocked() && config.regulatoryLocked()) {
            // allow updating display/limits only if not trying to unlock? keep locked flag
        }
        if (doc.getRiskLevel() != null && doc.isRegulatoryLocked()) {
            throw new IllegalStateException("监管锁定等级不可修改: " + config.riskLevel());
        }
        doc.setRiskLevel(config.riskLevel());
        doc.setDisplayName(config.displayName());
        doc.setDisplayNameEnglish(config.displayNameEnglish());
        doc.setDescription(config.description());
        doc.setDailyNonCounterLimit(config.dailyNonCounterLimit());
        doc.setSingleTransactionLimit(config.singleTransactionLimit());
        doc.setDailyTransferLimit(config.dailyTransferLimit());
        doc.setSortOrder(config.sortOrder());
        doc.setRegulatoryLocked(config.regulatoryLocked());
        return toRiskLevelConfig(riskLevelConfigRepo.save(doc));
    }

    public String saveRatingRecord(Map<String, Object> record, String requestId) {
        if (requestId != null) {
            Optional<RatingRecordDocument> existing = ratingRecordRepo.findByRequestId(requestId);
            if (existing.isPresent()) {
                return existing.get().getId();
            }
        }

        RatingRecordDocument doc = new RatingRecordDocument();
        doc.setId("rating-" + UUID.randomUUID().toString().substring(0, 8));
        doc.setRequestId(requestId);
        doc.setCustomerId((String) record.get("customerId"));
        doc.setCustomerType((String) record.get("customerType"));
        doc.setEvaluatedAt(parseInstant(record.get("evaluatedAt")));
        doc.setRuleSetId((String) record.get("ruleSetId"));
        doc.setRuleSetVersion(record.get("ruleSetVersion") instanceof Number n ? n.intValue() : 0);
        doc.setSummary(castMap(record.get("summary")));
        doc.setFactsSnapshot(castMap(record.get("factsSnapshot")));
        doc.setRuleHits(castList(record.get("ruleHits")));
        doc.setSource((String) record.getOrDefault("source", "rating-service"));
        doc.setCreatedAt(Instant.now());
        ratingRecordRepo.save(doc);
        return doc.getId();
    }

    public List<RiskLevelConfig> getRiskLevelConfigs() {
        return riskLevelConfigRepo.findAllByOrderBySortOrderAsc().stream()
                .map(this::toRiskLevelConfig)
                .toList();
    }

    public List<Map<String, Object>> getRatingHistory(String customerId) {
        return ratingRecordRepo.findByCustomerIdOrderByEvaluatedAtDesc(customerId).stream()
                .map(this::ratingRecordToMap)
                .toList();
    }

    public List<Map<String, Object>> getRuleRevisions(String ruleId) {
        return ruleRevisionRepo.findByRuleIdOrderByRevisionNumberDesc(ruleId).stream()
                .map(this::revisionToMap)
                .toList();
    }

    public Map<String, Object> getRuleRevision(String revisionId) {
        return ruleRevisionRepo.findById(revisionId)
                .map(this::revisionToMap)
                .orElseThrow(() -> new IllegalArgumentException("Revision not found: " + revisionId));
    }

    public Map<String, Object> saveRuleRevision(String ruleId, Map<String, Object> body) {
        RuleDocument rule = ruleRepo.findById(ruleId)
                .orElseThrow(() -> new IllegalArgumentException("规则不存在: " + ruleId));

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
        if (body.get("changeRequestId") instanceof String changeRequestId) {
            doc.setChangeRequestId(changeRequestId);
        }
        if (doc.getSnapshotBefore().isEmpty()) {
            doc.setSnapshotBefore(ruleToSnapshot(toRule(rule)));
        }
        return revisionToMap(ruleRevisionRepo.save(doc));
    }

    public Rule ruleFromSnapshot(Map<String, Object> snapshot) {
        return toRuleFromMap(snapshot);
    }

    public Map<String, Object> ruleToSnapshot(Rule rule) {
        return toRuleMap(rule);
    }

    public Instant parseInstant(Object value) {
        if (value == null) {
            return Instant.now();
        }
        if (value instanceof Instant instant) {
            return instant;
        }
        return Instant.parse(value.toString());
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> castChangeList(Object value) {
        if (value instanceof List<?> list) {
            return list.stream().map(item -> (Map<String, Object>) item).toList();
        }
        return List.of();
    }

    private FieldSchema toFieldSchema(FieldSchemaDocument doc) {
        List<EnumItem> items = toEnumItems(doc);
        List<String> codes = items.isEmpty()
                ? (doc.getEnumValues() != null ? doc.getEnumValues() : List.of())
                : items.stream().filter(EnumItem::enabled).map(EnumItem::code).toList();
        return new FieldSchema(
                doc.getFieldKey(),
                doc.getDisplayName(),
                doc.getDataType(),
                doc.getOperators() != null ? doc.getOperators() : List.of(),
                codes,
                items.isEmpty() ? codes.stream().map(EnumItem::ofCode).toList() : items,
                doc.getValueSource());
    }

    private List<EnumItem> toEnumItems(FieldSchemaDocument doc) {
        if (doc.getEnumItems() != null && !doc.getEnumItems().isEmpty()) {
            return doc.getEnumItems().stream()
                    .map(item -> new EnumItem(
                            item.getCode(),
                            item.getLabelChinese() != null && !item.getLabelChinese().isBlank()
                                    ? item.getLabelChinese()
                                    : item.getCode(),
                            item.getLabelEnglish() != null ? item.getLabelEnglish() : "",
                            item.isEnabled()))
                    .toList();
        }
        if (doc.getEnumValues() != null) {
            return doc.getEnumValues().stream().map(EnumItem::ofCode).toList();
        }
        return List.of();
    }

    private FieldSchemaDocument toFieldSchemaDocument(FieldSchema schema) {
        FieldSchemaDocument doc = new FieldSchemaDocument();
        doc.setFieldKey(schema.fieldKey());
        doc.setDisplayName(schema.displayName());
        doc.setDataType(schema.dataType());
        doc.setOperators(schema.operators());
        List<EnumItem> items = schema.enumItems() != null && !schema.enumItems().isEmpty()
                ? schema.enumItems()
                : (schema.enumValues() != null
                        ? schema.enumValues().stream().map(EnumItem::ofCode).toList()
                        : List.of());
        doc.setEnumItems(items.stream().map(this::toEnumItemDocument).toList());
        doc.setEnumValues(items.stream().filter(EnumItem::enabled).map(EnumItem::code).toList());
        doc.setValueSource(schema.valueSource());
        return doc;
    }

    private EnumItemDocument toEnumItemDocument(EnumItem item) {
        EnumItemDocument doc = new EnumItemDocument();
        doc.setCode(item.code());
        doc.setLabelChinese(item.labelChinese());
        doc.setLabelEnglish(item.labelEnglish());
        doc.setEnabled(item.enabled());
        return doc;
    }

    private RuleSet toRuleSet(RuleSetDocument doc) {
        return new RuleSet(
                doc.getId(),
                CustomerType.fromString(doc.getCustomerType()),
                doc.getBaseRuleSetId(),
                doc.getVersion(),
                doc.getStatus(),
                doc.getRuleIds() != null ? doc.getRuleIds() : List.of());
    }

    private Rule toRule(RuleDocument doc) {
        List<Segment> segments = doc.getSegments() == null ? List.of() : doc.getSegments().stream()
                .map(this::toSegment)
                .toList();
        List<EnumScore> enumScores = doc.getEnumScores() == null ? List.of() : doc.getEnumScores().stream()
                .map(this::toEnumScore)
                .toList();
        InheritanceMode mode = doc.getInheritanceMode() != null
                ? InheritanceMode.valueOf(doc.getInheritanceMode())
                : null;
        return new Rule(
                doc.getId(),
                doc.getRuleSetId(),
                CustomerType.fromString(doc.getCustomerType()),
                doc.getName(),
                RuleType.valueOf(doc.getRuleType()),
                doc.getPriority(),
                doc.isEnabled(),
                doc.getField(),
                segments,
                enumScores,
                doc.getCondition(),
                doc.getAction(),
                mode,
                doc.getBaseRuleId(),
                doc.getRuleCategory() != null ? doc.getRuleCategory() : "BUSINESS",
                doc.isLocked(),
                doc.getDescription(),
                doc.getRegulationRef());
    }

    private RuleDocument toRuleDocument(Rule rule) {
        RuleDocument doc = new RuleDocument();
        doc.setId(rule.id());
        doc.setRuleSetId(rule.ruleSetId());
        doc.setCustomerType(rule.customerType().name());
        doc.setName(rule.name());
        doc.setRuleType(rule.ruleType().name());
        doc.setPriority(rule.priority());
        doc.setEnabled(rule.enabled());
        doc.setField(rule.field());
        doc.setSegments(rule.segments() == null ? null : rule.segments().stream().map(this::fromSegment).toList());
        doc.setEnumScores(rule.enumScores() == null ? null : rule.enumScores().stream().map(this::fromEnumScore).toList());
        doc.setCondition(rule.condition());
        doc.setAction(rule.action());
        if (rule.inheritanceMode() != null) {
            doc.setInheritanceMode(rule.inheritanceMode().name());
        }
        doc.setBaseRuleId(rule.baseRuleId());
        doc.setRuleCategory(rule.ruleCategory());
        doc.setLocked(rule.locked());
        doc.setDescription(rule.description());
        doc.setRegulationRef(rule.regulationRef());
        return doc;
    }

    @SuppressWarnings("unchecked")
    private Rule toRuleFromMap(Map<String, Object> doc) {
        List<Map<String, Object>> segmentMaps = (List<Map<String, Object>>) doc.get("segments");
        List<Segment> segments = segmentMaps == null ? List.of() : segmentMaps.stream().map(this::toSegment).toList();
        List<Map<String, Object>> enumScoreMaps = (List<Map<String, Object>>) doc.get("enumScores");
        List<EnumScore> enumScores = enumScoreMaps == null ? List.of() : enumScoreMaps.stream().map(this::toEnumScore).toList();
        InheritanceMode mode = doc.get("inheritanceMode") != null
                ? InheritanceMode.valueOf((String) doc.get("inheritanceMode"))
                : null;
        return new Rule(
                (String) doc.get("id"),
                (String) doc.get("ruleSetId"),
                CustomerType.fromString((String) doc.get("customerType")),
                (String) doc.get("name"),
                RuleType.valueOf((String) doc.get("ruleType")),
                toInt(doc.get("priority")),
                !(doc.get("enabled") instanceof Boolean b) || b,
                (String) doc.get("field"),
                segments,
                enumScores,
                (Map<String, Object>) doc.get("condition"),
                (Map<String, Object>) doc.get("action"),
                mode,
                (String) doc.get("baseRuleId"),
                (String) doc.getOrDefault("ruleCategory", "BUSINESS"),
                doc.get("locked") instanceof Boolean locked && locked,
                (String) doc.get("description"),
                (String) doc.get("regulationRef"));
    }

    private RiskLevelConfig toRiskLevelConfig(RiskLevelConfigDocument doc) {
        long dailyTransfer = doc.getDailyTransferLimit() > 0
                ? doc.getDailyTransferLimit()
                : doc.getDailyNonCounterLimit();
        return new RiskLevelConfig(
                doc.getRiskLevel(),
                doc.getDisplayName(),
                doc.getDisplayNameEnglish(),
                doc.getDescription(),
                doc.getDailyNonCounterLimit(),
                doc.getSingleTransactionLimit(),
                dailyTransfer,
                doc.getSortOrder(),
                doc.isRegulatoryLocked());
    }

    private ScoreMapping toScoreMapping(ScoreMappingDocument doc) {
        List<ScoreMappingEntry> entries = doc.getMappings() == null ? List.of() : doc.getMappings().stream()
                .map(m -> new ScoreMappingEntry(
                        toInt(m.get("minScore")),
                        toInt(m.get("maxScore")),
                        (String) m.get("riskLevel"),
                        BigDecimal.valueOf(toLong(m.get("transferLimit")))))
                .toList();
        return new ScoreMapping(
                doc.getId(),
                CustomerType.fromString(doc.getCustomerType()),
                entries,
                doc.getDefaultRiskLevel());
    }

    private Map<String, Object> toRuleMap(Rule rule) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", rule.id());
        map.put("ruleSetId", rule.ruleSetId());
        map.put("customerType", rule.customerType().name());
        map.put("name", rule.name());
        map.put("ruleType", rule.ruleType().name());
        map.put("priority", rule.priority());
        map.put("enabled", rule.enabled());
        map.put("field", rule.field());
        map.put("segments", rule.segments() == null ? null : rule.segments().stream().map(this::fromSegment).toList());
        map.put("enumScores", rule.enumScores() == null ? null : rule.enumScores().stream().map(this::fromEnumScore).toList());
        map.put("condition", rule.condition());
        map.put("action", rule.action());
        if (rule.inheritanceMode() != null) {
            map.put("inheritanceMode", rule.inheritanceMode().name());
        }
        map.put("baseRuleId", rule.baseRuleId());
        map.put("ruleCategory", rule.ruleCategory());
        map.put("locked", rule.locked());
        map.put("description", rule.description());
        map.put("regulationRef", rule.regulationRef());
        return map;
    }

    private Map<String, Object> revisionToMap(RuleRevisionDocument doc) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", doc.getId());
        map.put("ruleId", doc.getRuleId());
        map.put("revisionNumber", doc.getRevisionNumber());
        map.put("changedAt", doc.getChangedAt());
        map.put("changedBy", doc.getChangedBy());
        map.put("changeCount", doc.getChangeCount());
        map.put("summary", doc.getSummary());
        map.put("snapshotBefore", doc.getSnapshotBefore());
        map.put("snapshotAfter", doc.getSnapshotAfter());
        map.put("changes", doc.getChanges());
        map.put("changeRequestId", doc.getChangeRequestId());
        return map;
    }

    private Map<String, Object> ratingRecordToMap(RatingRecordDocument doc) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", doc.getId());
        map.put("requestId", doc.getRequestId());
        map.put("customerId", doc.getCustomerId());
        map.put("customerType", doc.getCustomerType());
        map.put("evaluatedAt", doc.getEvaluatedAt());
        map.put("ruleSetId", doc.getRuleSetId());
        map.put("ruleSetVersion", doc.getRuleSetVersion());
        map.put("summary", doc.getSummary());
        map.put("factsSnapshot", doc.getFactsSnapshot());
        map.put("ruleHits", doc.getRuleHits());
        map.put("source", doc.getSource());
        map.put("createdAt", doc.getCreatedAt());
        return map;
    }

    private Segment toSegment(Map<String, Object> seg) {
        return new Segment(
                toDoubleObj(seg.get("min")),
                toDoubleObj(seg.get("max")),
                !(seg.get("minInclusive") instanceof Boolean b) || b,
                seg.get("maxInclusive") instanceof Boolean b && b,
                toInt(seg.get("score")));
    }

    private EnumScore toEnumScore(Map<String, Object> entry) {
        return new EnumScore(String.valueOf(entry.get("value")), toInt(entry.get("score")));
    }

    private Map<String, Object> fromSegment(Segment segment) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("min", segment.min());
        map.put("max", segment.max());
        map.put("minInclusive", segment.minInclusive());
        map.put("maxInclusive", segment.maxInclusive());
        map.put("score", segment.score());
        return map;
    }

    private Map<String, Object> fromEnumScore(EnumScore entry) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("value", entry.value());
        map.put("score", entry.score());
        return map;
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

    private int toInt(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }

    private long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private Double toDoubleObj(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        return Double.parseDouble(value.toString());
    }
}
