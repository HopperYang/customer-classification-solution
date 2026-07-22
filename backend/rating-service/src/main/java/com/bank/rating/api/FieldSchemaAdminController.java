package com.bank.rating.api;

import com.bank.rating.domain.FieldSchema;
import com.bank.rating.service.FieldSchemaManagementService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/field-schemas")
public class FieldSchemaAdminController {

    private final FieldSchemaManagementService fieldSchemaManagementService;

    public FieldSchemaAdminController(FieldSchemaManagementService fieldSchemaManagementService) {
        this.fieldSchemaManagementService = fieldSchemaManagementService;
    }

    @GetMapping
    public List<FieldSchema> list() {
        return fieldSchemaManagementService.listFieldSchemas();
    }

    @GetMapping("/{fieldKey}")
    public FieldSchema get(@PathVariable String fieldKey) {
        try {
            return fieldSchemaManagementService.getFieldSchema(fieldKey);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage());
        }
    }

    @PostMapping
    public FieldSchema create(@RequestBody FieldSchema schema) {
        try {
            return fieldSchemaManagementService.createFieldSchema(schema);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }

    @PutMapping("/{fieldKey}")
    public FieldSchema update(@PathVariable String fieldKey, @RequestBody FieldSchema schema) {
        try {
            return fieldSchemaManagementService.updateFieldSchema(fieldKey, schema);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }

    @PostMapping("/{fieldKey}/missing-enum-scores")
    public Map<String, Object> missingEnumScores(@PathVariable String fieldKey,
                                                 @RequestBody(required = false) Map<String, Object> body) {
        try {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> raw = body != null && body.get("enumScores") instanceof List<?> list
                    ? (List<Map<String, Object>>) list
                    : List.of();
            List<com.bank.rating.domain.EnumScore> scores = raw.stream()
                    .map(m -> new com.bank.rating.domain.EnumScore(
                            String.valueOf(m.get("value")),
                            m.get("score") instanceof Number n ? n.intValue() : 0))
                    .toList();
            List<String> missing = fieldSchemaManagementService.missingEnumScores(fieldKey, scores);
            return Map.of(
                    "fieldKey", fieldKey,
                    "missingCodes", missing,
                    "defaultScoreIfMissing", 0,
                    "message", "未配置得分的枚举值引擎按 0 分计算");
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }

    @GetMapping("/meta/data-types")
    public Map<String, List<String>> dataTypeOperators() {
        return Map.of(
                "NUMBER", List.of("EQ", "NE", "GT", "GTE", "LT", "LTE", "BETWEEN"),
                "ENUM", List.of("EQ", "NE", "IN", "NOT_IN"),
                "BOOLEAN", List.of("EQ"),
                "STRING", List.of("EQ", "NE", "CONTAINS"));
    }
}
