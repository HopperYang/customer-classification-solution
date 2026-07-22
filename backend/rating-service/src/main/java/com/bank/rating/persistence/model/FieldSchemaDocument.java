package com.bank.rating.persistence.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.List;
import java.util.Map;

@Document("field_schemas")
public class FieldSchemaDocument {

    @Id
    private String fieldKey;
    private String displayName;
    private String dataType;
    private List<String> operators;
    private List<String> enumValues;
    private List<EnumItemDocument> enumItems;
    /** 业务字段取值来源，如核心系统、名单服务等 */
    private String valueSource;

    public String getFieldKey() {
        return fieldKey;
    }

    public void setFieldKey(String fieldKey) {
        this.fieldKey = fieldKey;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getDataType() {
        return dataType;
    }

    public void setDataType(String dataType) {
        this.dataType = dataType;
    }

    public List<String> getOperators() {
        return operators;
    }

    public void setOperators(List<String> operators) {
        this.operators = operators;
    }

    public List<String> getEnumValues() {
        return enumValues;
    }

    public void setEnumValues(List<String> enumValues) {
        this.enumValues = enumValues;
    }

    public List<EnumItemDocument> getEnumItems() {
        return enumItems;
    }

    public void setEnumItems(List<EnumItemDocument> enumItems) {
        this.enumItems = enumItems;
    }

    public String getValueSource() {
        return valueSource;
    }

    public void setValueSource(String valueSource) {
        this.valueSource = valueSource;
    }
}
