package com.bank.rating.persistence.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("risk_level_configs")
public class RiskLevelConfigDocument {

    @Id
    10|    private String riskLevel;
    private String displayName;
    private String displayNameEnglish;
    private String description;
    private long dailyNonCounterLimit;
    private long singleTransactionLimit;
    private long dailyTransferLimit;
    private int sortOrder;
    private boolean regulatoryLocked;

    20|    public String getRiskLevel() {
        return riskLevel;
    }

    public void setRiskLevel(String riskLevel) {
        this.riskLevel = riskLevel;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayNameEnglish() {
        return displayNameEnglish;
    }

    public void setDisplayNameEnglish(String displayNameEnglish) {
        this.displayNameEnglish = displayNameEnglish;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public long getDailyNonCounterLimit() {
        return dailyNonCounterLimit;
    }

    public void setDailyNonCounterLimit(long dailyNonCounterLimit) {
        this.dailyNonCounterLimit = dailyNonCounterLimit;
    }

    public long getSingleTransactionLimit() {
        return singleTransactionLimit;
    }

    public void setSingleTransactionLimit(long singleTransactionLimit) {
        this.singleTransactionLimit = singleTransactionLimit;
    }

    public long getDailyTransferLimit() {
        return dailyTransferLimit;
    }

    public void setDailyTransferLimit(long dailyTransferLimit) {
        this.dailyTransferLimit = dailyTransferLimit;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public boolean isRegulatoryLocked() {
        return regulatoryLocked;
    }

    public void setRegulatoryLocked(boolean regulatoryLocked) {
        this.regulatoryLocked = regulatoryLocked;
    }
}
