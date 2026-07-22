package com.bank.rating.persistence.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.List;
import java.util.Map;

@Document("score_mappings")
public class ScoreMappingDocument {

    @Id
    private String id;
    private String customerType;
    private String status;
    private List<Map<String, Object>> mappings;
    private String defaultRiskLevel;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getCustomerType() {
        return customerType;
    }

    public void setCustomerType(String customerType) {
        this.customerType = customerType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public List<Map<String, Object>> mappings() {
        return mappings;
    }

    public List<Map<String, Object>> getMappings() {
        return mappings;
    }

    public void setMappings(List<Map<String, Object>> mappings) {
        this.mappings = mappings;
    }

    public String getDefaultRiskLevel() {
        return defaultRiskLevel;
    }

    public void setDefaultRiskLevel(String defaultRiskLevel) {
        this.defaultRiskLevel = defaultRiskLevel;
    }
}
