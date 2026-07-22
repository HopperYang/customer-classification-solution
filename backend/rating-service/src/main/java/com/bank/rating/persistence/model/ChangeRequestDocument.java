package com.bank.rating.persistence.model;

import com.bank.rating.domain.ChangeRequestStatus;
import com.bank.rating.domain.ChangeRequestType;
import com.bank.rating.domain.ChangeTargetType;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Document("change_requests")
public class ChangeRequestDocument {

    @Id
    private String id;
    private ChangeRequestType requestType;
    private ChangeTargetType targetType;
    private String targetId;
    private ChangeRequestStatus status;
    private String title;
    private String reason;
    private Map<String, Object> snapshotBefore;
    private Map<String, Object> snapshotAfter;
    private List<Map<String, Object>> changes;
    private MakerInfo maker;
    private CheckerInfo checker;
    private Instant createdAt;
    private Instant updatedAt;
    private Integer baseVersion;

    public static class MakerInfo {
        private String userId;
        private String username;
        private Instant submittedAt;

        public MakerInfo() {
        }

        public MakerInfo(String userId, String username, Instant submittedAt) {
            this.userId = userId;
            this.username = username;
            this.submittedAt = submittedAt;
        }

        public String getUserId() {
            return userId;
        }

        public void setUserId(String userId) {
            this.userId = userId;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public Instant getSubmittedAt() {
            return submittedAt;
        }

        public void setSubmittedAt(Instant submittedAt) {
            this.submittedAt = submittedAt;
        }
    }

    public static class CheckerInfo {
        private String userId;
        private String username;
        private Instant reviewedAt;
        private String comment;

        public CheckerInfo() {
        }

        public CheckerInfo(String userId, String username, Instant reviewedAt, String comment) {
            this.userId = userId;
            this.username = username;
            this.reviewedAt = reviewedAt;
            this.comment = comment;
        }

        public String getUserId() {
            return userId;
        }

        public void setUserId(String userId) {
            this.userId = userId;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public Instant getReviewedAt() {
            return reviewedAt;
        }

        public void setReviewedAt(Instant reviewedAt) {
            this.reviewedAt = reviewedAt;
        }

        public String getComment() {
            return comment;
        }

        public void setComment(String comment) {
            this.comment = comment;
        }
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public ChangeRequestType getRequestType() {
        return requestType;
    }

    public void setRequestType(ChangeRequestType requestType) {
        this.requestType = requestType;
    }

    public ChangeTargetType getTargetType() {
        return targetType;
    }

    public void setTargetType(ChangeTargetType targetType) {
        this.targetType = targetType;
    }

    public String getTargetId() {
        return targetId;
    }

    public void setTargetId(String targetId) {
        this.targetId = targetId;
    }

    public ChangeRequestStatus getStatus() {
        return status;
    }

    public void setStatus(ChangeRequestStatus status) {
        this.status = status;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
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

    public MakerInfo getMaker() {
        return maker;
    }

    public void setMaker(MakerInfo maker) {
        this.maker = maker;
    }

    public CheckerInfo getChecker() {
        return checker;
    }

    public void setChecker(CheckerInfo checker) {
        this.checker = checker;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Integer getBaseVersion() {
        return baseVersion;
    }

    public void setBaseVersion(Integer baseVersion) {
        this.baseVersion = baseVersion;
    }
}
