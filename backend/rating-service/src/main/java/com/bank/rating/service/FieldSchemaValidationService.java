package com.bank.rating.service;

import com.bank.rating.domain.EnumItem;
import com.bank.rating.domain.FieldSchema;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class FieldSchemaValidationService {

    private static final Pattern FIELD_KEY_PATTERN = Pattern.compile("^[a-z][a-zA-Z0-9_]*$");
    private static final Set<String> DATA_TYPES = Set.of("NUMBER", "ENUM", "BOOLEAN", "STRING");
    private static final Set<String> ALL_OPERATORS = Set.of(
            "EQ", "NE", "GT", "GTE", "LT", "LTE", "BETWEEN", "IN", "NOT_IN", "CONTAINS");

    public void validate(FieldSchema schema, boolean isCreate) {
        if (schema.fieldKey() == null || schema.fieldKey().isBlank()) {
            throw new IllegalArgumentException("字段 Key 不能为空");
        }
        if (!FIELD_KEY_PATTERN.matcher(schema.fieldKey()).matches()) {
            throw new IllegalArgumentException("字段 Key 须以小写字母开头，仅含字母、数字、下划线");
        }
        if (schema.displayName() == null || schema.displayName().isBlank()) {
            throw new IllegalArgumentException("显示名称不能为空");
        }
        if (schema.dataType() == null || !DATA_TYPES.contains(schema.dataType())) {
            throw new IllegalArgumentException("不支持的数据类型: " + schema.dataType());
        }
        if (schema.operators() == null || schema.operators().isEmpty()) {
            throw new IllegalArgumentException("至少选择一个运算符");
        }
        for (String op : schema.operators()) {
            if (!ALL_OPERATORS.contains(op)) {
                throw new IllegalArgumentException("未知运算符: " + op);
            }
            if (!operatorsForType(schema.dataType()).contains(op)) {
                throw new IllegalArgumentException("数据类型 " + schema.dataType() + " 不支持运算符 " + op);
            }
        }
        if ("ENUM".equals(schema.dataType())) {
            List<String> codes = schema.effectiveEnumCodes();
            if (codes.isEmpty()) {
                throw new IllegalArgumentException("ENUM 类型须配置至少一个启用的枚举值");
            }
            if (schema.enumItems() != null) {
                Set<String> seen = new java.util.HashSet<>();
                for (EnumItem item : schema.enumItems()) {
                    if (item.code() == null || item.code().isBlank()) {
                        throw new IllegalArgumentException("枚举 code 不能为空");
                    }
                    if (!seen.add(item.code())) {
                        throw new IllegalArgumentException("枚举 code 重复: " + item.code());
                    }
                }
            }
        } else if ((schema.enumValues() != null && !schema.enumValues().isEmpty())
                || (schema.enumItems() != null && !schema.enumItems().isEmpty())) {
            throw new IllegalArgumentException("非 ENUM 类型不应配置枚举值");
        }
    }

    public List<String> defaultOperators(String dataType) {
        return operatorsForType(dataType);
    }

    private List<String> operatorsForType(String dataType) {
        return switch (dataType) {
            case "NUMBER" -> List.of("EQ", "NE", "GT", "GTE", "LT", "LTE", "BETWEEN");
            case "ENUM" -> List.of("EQ", "NE", "IN", "NOT_IN");
            case "BOOLEAN" -> List.of("EQ");
            case "STRING" -> List.of("EQ", "NE", "CONTAINS");
            default -> List.of("EQ");
        };
    }
}
