package com.bank.rating.persistence.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Document("rules")
public class RuleDocument {

    @Id
    private String id;
    private String ruleSetId;
    private String customerType;
    private String name;
    private String ruleType;
    private int priority;
    private boolean enabled;
    private String field;
    private List<Map<String, Object>> segments;
    private List<Map<String, Object>> enumScores;
    private Map<String, Object> condition;
    private Map<String, Object> action;
    private String inheritanceMode;
    private String baseRuleId;
    /** REGULATORY | BUSINESS */
    private String ruleCategory;
    /** 监管规则不可随意修改 */
    private boolean locked;
    private String description;
    /** 监管依据，如 反洗钱法第XX条 */
    private String regulationRef;
    /** 每次批准 apply +1 */
    private int configVersion = 1;
    private String lastChangeRequestId;
    private Instant effectiveFrom;
    private String effectiveBy;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getRuleSetId() {
        return ruleSetId;
    }

    public void setRuleSetId(String ruleSetId) {
        this.ruleSetId = ruleSetId;
    }

    public String getCustomerType() {
        return customerType;
    }

    public void setCustomerType(String customerType) {
        this.customerType = customerType;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getRuleType() {
        return ruleType;
    }

    public void setRuleType(String ruleType) {
        this.ruleType = ruleType;
    }

    public int getPriority() {
        return priority;
    }

    public void setPriority(int priority) {
        this.priority = priority;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getField() {
        return field;
    }

    public void setField(String field) {
        this.field = field;
    }

    public List<Map<String, Object>> getSegments() {
        return segments;
    }

    public void setSegments(List<Map<String, Object>> segments) {
        this.segments = segments;
    }

    public List<Map<String, Object>> getEnumScores() {
        return enumScores;
    }

    public void setEnumScores(List<Map<String, Object>> enumScores) {
        this.enumScores = enumScores;
    }

    public Map<String, Object> getCondition() {
        return condition;
    }

    public void setCondition(Map<String, Object> condition) {
        this.condition = condition;
    }

    public Map<String, Object> getAction() {
        return action;
    }

    public void setAction(Map<String, Object> action) {
        this.action = action;
    }

    public String getInheritanceMode() {
        return inheritanceMode;
    }

    public void setInheritanceMode(String inheritanceMode) {
        this.inheritanceMode = inheritanceMode;
    }

    public String getBaseRuleId() {
        return baseRuleId;
    }

    public void setBaseRuleId(String baseRuleId) {
        this.baseRuleId = baseRuleId;
    }

    public String getRuleCategory() {
        return ruleCategory;
    }

    public void setRuleCategory(String ruleCategory) {
        this.ruleCategory = ruleCategory;
    }

    public boolean isLocked() {
        return locked;
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getRegulationRef() {
        return regulationRef;
    }

    public void setRegulationRef(String regulationRef) {
        this.regulationRef = regulationRef;
    }

    public int getConfigVersion() {
        return configVersion;
    }

    public void setConfigVersion(int configVersion) {
        this.configVersion = configVersion;
    }

    public String getLastChangeRequestId() {
        return lastChangeRequestId;
    }

    public void setLastChangeRequestId(String lastChangeRequestId) {
        this.lastChangeRequestId = lastChangeRequestId;
    }

    public Instant getEffectiveFrom() {
        return effectiveFrom;
    }

    public void setEffectiveFrom(Instant effectiveFrom) {
        this.effectiveFrom = effectiveFrom;
    }

    public String getEffectiveBy() {
        return effectiveBy;
    }

    public void setEffectiveBy(String effectiveBy) {
        this.effectiveBy = effectiveBy;
    }
}
