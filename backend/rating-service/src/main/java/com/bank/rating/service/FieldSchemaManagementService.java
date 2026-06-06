package com.bank.rating.service;

import com.bank.rating.domain.FieldSchema;
import com.bank.rating.infrastructure.cep.CepClient;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class FieldSchemaManagementService {

    private final CepClient cepClient;
    private final FieldSchemaValidationService validationService;

    public FieldSchemaManagementService(CepClient cepClient, FieldSchemaValidationService validationService) {
        this.cepClient = cepClient;
        this.validationService = validationService;
    }

    public List<FieldSchema> listFieldSchemas() {
        return cepClient.getFieldSchemas();
    }

    public FieldSchema getFieldSchema(String fieldKey) {
        return cepClient.getFieldSchemas().stream()
                .filter(schema -> fieldKey.equals(schema.fieldKey()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("字段不存在: " + fieldKey));
    }

    public FieldSchema createFieldSchema(FieldSchema schema) {
        validationService.validate(schema, true);
        if (cepClient.fieldSchemaExists(schema.fieldKey())) {
            throw new IllegalArgumentException("字段 Key 已存在: " + schema.fieldKey());
        }
        return cepClient.createFieldSchema(schema);
    }

    public FieldSchema updateFieldSchema(String fieldKey, FieldSchema schema) {
        if (!fieldKey.equals(schema.fieldKey())) {
            throw new IllegalArgumentException("字段 Key 不可修改");
        }
        validationService.validate(schema, false);
        if (!cepClient.fieldSchemaExists(fieldKey)) {
            throw new IllegalArgumentException("字段不存在: " + fieldKey);
        }
        return cepClient.updateFieldSchema(schema);
    }
}
