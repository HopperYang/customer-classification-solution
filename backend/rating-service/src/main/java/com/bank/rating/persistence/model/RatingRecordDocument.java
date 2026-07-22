package com.bank.rating.persistence.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Document("rating_records")
public class RatingRecordDocument {

    @Id
    private String id;
    private String requestId;
    private String customerId;
    private String customerType;
    private Instant evaluatedAt;
    private String ruleSetId;
    private int ruleSetVersion;
    private Map<String, Object> summary;
    private Map<String, Object> factsSnapshot;
    private List<Map<String, Object>> ruleHits;
    private String source;
    private Instant createdAt;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getRequestId() {
        return requestId;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
    }

    public String getCustomerId() {
        return customerId;
    }

    public void setCustomerId(String customerId) {
        this.customerId = customerId;
    }

    public String getCustomerType() {
        return customerType;
    }

    public void setCustomerType(String customerType) {
        this.customerType = customerType;
    }

    public Instant getEvaluatedAt() {
        return evaluatedAt;
    }

    public void setEvaluatedAt(Instant evaluatedAt) {
        this.evaluatedAt = evaluatedAt;
    }

    public String getRuleSetId() {
        return ruleSetId;
    }

    public void setRuleSetId(String ruleSetId) {
        this.ruleSetId = ruleSetId;
    }

    public int getRuleSetVersion() {
        return ruleSetVersion;
    }

    public void setRuleSetVersion(int ruleSetVersion) {
        this.ruleSetVersion = ruleSetVersion;
    }

    public Map<String, Object> getSummary() {
        return summary;
    }

    public void setSummary(Map<String, Object> summary) {
        this.summary = summary;
    }

    public Map<String, Object> getFactsSnapshot() {
        return factsSnapshot;
    }

    public void setFactsSnapshot(Map<String, Object> factsSnapshot) {
        this.factsSnapshot = factsSnapshot;
    }

    public List<Map<String, Object>> getRuleHits() {
        return ruleHits;
    }

    public void setRuleHits(List<Map<String, Object>> ruleHits) {
        this.ruleHits = ruleHits;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
