package com.bank.rating.infrastructure.cep;

import com.bank.rating.domain.*;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Component
public class CepClient {

    private final WebClient webClient;

    public CepClient(WebClient.Builder builder, CepProperties properties) {
        this.webClient = builder.baseUrl(properties.baseUrl()).build();
    }

    public List<FieldSchema> getFieldSchemas() {
        List<Map<String, Object>> docs = webClient.get()
                .uri("/v1/field-schemas")
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<List<Map<String, Object>>>() {})
                .block();
        if (docs == null) {
            return List.of();
        }
        return docs.stream().map(this::toFieldSchema).toList();
    }

    public FieldSchema getFieldSchema(String fieldKey) {
        Map<String, Object> doc = webClient.get()
                .uri("/v1/field-schemas/{fieldKey}", fieldKey)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .block();
        if (doc == null) {
            throw new CepClientException("Field schema not found: " + fieldKey);
        }
        return toFieldSchema(doc);
    }

    public boolean fieldSchemaExists(String fieldKey) {
        return getFieldSchemas().stream().anyMatch(schema -> fieldKey.equals(schema.fieldKey()));
    }

    public FieldSchema createFieldSchema(FieldSchema schema) {
        Map<String, Object> saved = webClient.post()
                .uri("/v1/field-schemas")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(fromFieldSchema(schema))
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .block();
        return toFieldSchema(saved);
    }

    public FieldSchema updateFieldSchema(FieldSchema schema) {
        Map<String, Object> saved = webClient.put()
                .uri("/v1/field-schemas/{fieldKey}", schema.fieldKey())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(fromFieldSchema(schema))
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .block();
        return toFieldSchema(saved);
    }

    private Map<String, Object> fromFieldSchema(FieldSchema schema) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("fieldKey", schema.fieldKey());
        map.put("displayName", schema.displayName());
        map.put("dataType", schema.dataType());
        map.put("operators", schema.operators());
        map.put("enumValues", schema.enumValues());
        map.put("valueSource", schema.valueSource());
        return map;
    }

    public RuleSet getActiveRuleSet(CustomerType type) {
        List<Map<String, Object>> sets = webClient.get()
                .uri(uri -> uri.path("/v1/rulesets")
                        .queryParam("customerType", type.name())
                        .queryParam("status", "ACTIVE")
                        .build())
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<List<Map<String, Object>>>() {})
                .block();
        if (sets == null || sets.isEmpty()) {
            throw new CepClientException("No active ruleset for " + type);
        }
        return toRuleSet(sets.get(0));
    }

    public List<Rule> getRulesByRuleSetId(String ruleSetId) {
        List<Map<String, Object>> docs = webClient.get()
                .uri("/v1/rulesets/{id}/rules", ruleSetId)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<List<Map<String, Object>>>() {})
                .block();
        if (docs == null) {
            return List.of();
        }
        return docs.stream().map(this::toRule).toList();
    }

    public Rule saveRule(Rule rule) {
        Map<String, Object> body = toRuleMap(rule);
        Map<String, Object> saved = webClient.post()
                .uri("/v1/rules")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .block();
        return toRule(saved);
    }

    public Rule updateRule(Rule rule) {
        Map<String, Object> body = toRuleMap(rule);
        Map<String, Object> saved = webClient.put()
                .uri("/v1/rules/{id}", rule.id())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .block();
        return toRule(saved);
    }

    public ScoreMapping getScoreMapping(CustomerType type) {
        Map<String, Object> doc = webClient.get()
                .uri(uri -> uri.path("/v1/score-mappings")
                        .queryParam("customerType", type.name())
                        .queryParam("status", "ACTIVE")
                        .build())
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .block();
        return toScoreMapping(doc);
    }

    public String saveRatingRecord(Map<String, Object> record, String requestId) {
        Map<String, Object> response = webClient.post()
                .uri("/v1/rating-records")
                .header("Idempotency-Key", requestId)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(record)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .block();
        if (response == null) {
            throw new CepClientException("Empty response from CEP when saving rating");
        }
        return (String) response.get("recordId");
    }

    public Rule getRule(String ruleId) {
        Map<String, Object> doc = webClient.get()
                .uri("/v1/rules/{id}", ruleId)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .block();
        return toRule(doc);
    }

    public List<RiskLevelConfig> getRiskLevelConfigs() {
        List<Map<String, Object>> docs = webClient.get()
                .uri("/v1/risk-level-configs")
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<List<Map<String, Object>>>() {})
                .block();
        if (docs == null) {
            return List.of();
        }
        return docs.stream().map(this::toRiskLevelConfig).toList();
    }

    public List<Map<String, Object>> getRatingHistory(String customerId) {
        List<Map<String, Object>> docs = webClient.get()
                .uri(uri -> uri.path("/v1/rating-records").queryParam("customerId", customerId).build())
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<List<Map<String, Object>>>() {})
                .block();
        return docs != null ? docs : List.of();
    }

    public List<Map<String, Object>> getRuleRevisions(String ruleId) {
        List<Map<String, Object>> docs = webClient.get()
                .uri("/v1/rules/{id}/revisions", ruleId)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<List<Map<String, Object>>>() {})
                .block();
        return docs != null ? docs : List.of();
    }

    public Map<String, Object> getRuleRevision(String revisionId) {
        Map<String, Object> doc = webClient.get()
                .uri("/v1/rules/revisions/{id}", revisionId)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .block();
        if (doc == null) {
            throw new CepClientException("Revision not found: " + revisionId);
        }
        return doc;
    }

    public Map<String, Object> saveRuleRevision(String ruleId, Map<String, Object> body) {
        Map<String, Object> saved = webClient.post()
                .uri("/v1/rules/{id}/revisions", ruleId)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .block();
        if (saved == null) {
            throw new CepClientException("Empty response when saving rule revision");
        }
        return saved;
    }

    public Rule ruleFromSnapshot(Map<String, Object> snapshot) {
        return toRule(snapshot);
    }

    public Map<String, Object> ruleToSnapshot(Rule rule) {
        return toRuleMap(rule);
    }

    public Instant parseInstant(Object value) {
        if (value == null) {
            return null;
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

    private FieldSchema toFieldSchema(Map<String, Object> doc) {
        return new FieldSchema(
                (String) doc.get("fieldKey"),
                (String) doc.get("displayName"),
                (String) doc.get("dataType"),
                castStringList(doc.get("operators")),
                castStringList(doc.get("enumValues")),
                (String) doc.get("valueSource"));
    }

    private RuleSet toRuleSet(Map<String, Object> doc) {
        return new RuleSet(
                (String) doc.get("id"),
                CustomerType.fromString((String) doc.get("customerType")),
                (String) doc.get("baseRuleSetId"),
                toInt(doc.get("version")),
                (String) doc.get("status"),
                castStringList(doc.get("ruleIds")));
    }

    @SuppressWarnings("unchecked")
    private Rule toRule(Map<String, Object> doc) {
        List<Map<String, Object>> segmentMaps = (List<Map<String, Object>>) doc.get("segments");
        List<Segment> segments = segmentMaps == null ? List.of() : segmentMaps.stream()
                .map(this::toSegment)
                .toList();

        List<Map<String, Object>> enumScoreMaps = (List<Map<String, Object>>) doc.get("enumScores");
        List<EnumScore> enumScores = enumScoreMaps == null ? List.of() : enumScoreMaps.stream()
                .map(this::toEnumScore)
                .toList();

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
                doc.get("enabled") instanceof Boolean b ? b : true,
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

    private RiskLevelConfig toRiskLevelConfig(Map<String, Object> doc) {
        return new RiskLevelConfig(
                (String) doc.get("riskLevel"),
                (String) doc.get("displayName"),
                (String) doc.get("description"),
                toLong(doc.get("dailyNonCounterLimit")),
                toLong(doc.get("singleTransactionLimit")),
                toInt(doc.get("sortOrder")),
                doc.get("regulatoryLocked") instanceof Boolean b && b);
    }

    private Segment toSegment(Map<String, Object> seg) {
        return new Segment(
                toDoubleObj(seg.get("min")),
                toDoubleObj(seg.get("max")),
                seg.get("minInclusive") instanceof Boolean b ? b : true,
                seg.get("maxInclusive") instanceof Boolean b ? b : false,
                toInt(seg.get("score")));
    }

    private EnumScore toEnumScore(Map<String, Object> entry) {
        return new EnumScore(String.valueOf(entry.get("value")), toInt(entry.get("score")));
    }

    @SuppressWarnings("unchecked")
    private ScoreMapping toScoreMapping(Map<String, Object> doc) {
        List<Map<String, Object>> mappings = (List<Map<String, Object>>) doc.get("mappings");
        List<ScoreMappingEntry> entries = mappings == null ? List.of() : mappings.stream()
                .map(m -> new ScoreMappingEntry(
                        toInt(m.get("minScore")),
                        toInt(m.get("maxScore")),
                        (String) m.get("riskLevel"),
                        BigDecimal.valueOf(toLong(m.get("transferLimit")))))
                .toList();
        return new ScoreMapping(
                (String) doc.get("id"),
                CustomerType.fromString((String) doc.get("customerType")),
                entries,
                (String) doc.get("defaultRiskLevel"));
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
        map.put("segments", rule.segments() == null ? null : rule.segments().stream()
                .map(this::fromSegment).toList());
        map.put("enumScores", rule.enumScores() == null ? null : rule.enumScores().stream()
                .map(this::fromEnumScore).toList());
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
    private List<String> castStringList(Object value) {
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return List.of();
    }

    private int toInt(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        return 0;
    }

    private long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return 0L;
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
