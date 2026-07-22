package com.bank.rating.service;

import com.bank.rating.domain.EnumScore;
import com.bank.rating.domain.FieldSchema;
import com.bank.rating.persistence.StrategyStore;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class FieldSchemaManagementService {

    private final StrategyStore strategyStore;
    private final FieldSchemaValidationService validationService;

    public FieldSchemaManagementService(StrategyStore strategyStore, FieldSchemaValidationService validationService) {
        this.strategyStore = strategyStore;
        this.validationService = validationService;
    }

    public List<FieldSchema> listFieldSchemas() {
        return strategyStore.getFieldSchemas();
    }

    public FieldSchema getFieldSchema(String fieldKey) {
        return strategyStore.getFieldSchemas().stream()
                .filter(schema -> fieldKey.equals(schema.fieldKey()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("字段不存在: " + fieldKey));
    }

    public FieldSchema createFieldSchema(FieldSchema schema) {
        validationService.validate(schema, true);
        if (strategyStore.fieldSchemaExists(schema.fieldKey())) {
            throw new IllegalArgumentException("字段 Key 已存在: " + schema.fieldKey());
        }
        return strategyStore.createFieldSchema(normalizeEnum(schema));
    }

    public FieldSchema updateFieldSchema(String fieldKey, FieldSchema schema) {
        if (!fieldKey.equals(schema.fieldKey())) {
            throw new IllegalArgumentException("字段 Key 不可修改");
        }
        validationService.validate(schema, false);
        if (!strategyStore.fieldSchemaExists(fieldKey)) {
            throw new IllegalArgumentException("字段不存在: " + fieldKey);
        }
        return strategyStore.updateFieldSchema(normalizeEnum(schema));
    }

    /**
     * 字段枚举中尚未出现在规则 enumScores 的 code；引擎对未配置按 0 分。
     */
    public List<String> missingEnumScores(String fieldKey, List<EnumScore> enumScores) {
        FieldSchema schema = getFieldSchema(fieldKey);
        Set<String> configured = enumScores == null ? Set.of()
                : enumScores.stream().map(EnumScore::value).collect(Collectors.toSet());
        return schema.effectiveEnumCodes().stream().filter(code -> !configured.contains(code)).toList();
    }

    private FieldSchema normalizeEnum(FieldSchema schema) {
        if (!"ENUM".equals(schema.dataType())) {
            return new FieldSchema(
                    schema.fieldKey(),
                    schema.displayName(),
                    schema.dataType(),
                    schema.operators(),
                    List.of(),
                    List.of(),
                    schema.valueSource());
        }
        return schema;
    }
}
