package com.bank.rating.persistence.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Document("rule_revisions")
public class RuleRevisionDocument {

    @Id
    private String id;
    private String ruleId;
    private int revisionNumber;
    private Instant changedAt;
    private String changedBy;
    private int changeCount;
    private String summary;
    private Map<String, Object> snapshotBefore;
    private Map<String, Object> snapshotAfter;
    private List<Map<String, Object>> changes;
    private String changeRequestId;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getRuleId() {
        return ruleId;
    }

    public void setRuleId(String ruleId) {
        this.ruleId = ruleId;
    }

    public int getRevisionNumber() {
        return revisionNumber;
    }

    public void setRevisionNumber(int revisionNumber) {
        this.revisionNumber = revisionNumber;
    }

    public Instant getChangedAt() {
        return changedAt;
    }

    public void setChangedAt(Instant changedAt) {
        this.changedAt = changedAt;
    }

    public String getChangedBy() {
        return changedBy;
    }

    public void setChangedBy(String changedBy) {
        this.changedBy = changedBy;
    }

    public int getChangeCount() {
        return changeCount;
    }

    public void setChangeCount(int changeCount) {
        this.changeCount = changeCount;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public Map<String, Object> getSnapshotBefore() {
        return snapshotBefore;
    }

    public void setSnapshotBefore(Map<String, Object> snapshotBefore) {
        this.snapshotBefore = snapshotBefore;
    }

    public Map<String, Object> getSnapshotAfter() {
        return snapshotAfter;
    }

    public void setSnapshotAfter(Map<String, Object> snapshotAfter) {
        this.snapshotAfter = snapshotAfter;
    }

    public List<Map<String, Object>> getChanges() {
        return changes;
    }

    public void setChanges(List<Map<String, Object>> changes) {
        this.changes = changes;
    }

    public String getChangeRequestId() {
        return changeRequestId;
    }

    public void setChangeRequestId(String changeRequestId) {
        this.changeRequestId = changeRequestId;
    }
}
