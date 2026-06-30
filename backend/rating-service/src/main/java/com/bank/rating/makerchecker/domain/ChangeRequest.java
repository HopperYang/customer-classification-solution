package com.bank.rating.makerchecker.domain;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record ChangeRequest(
        String id,
        ConfigDomain domain,
        ChangeOperation operation,
        String resourceId,
        String resourceLabel,
        ChangeRequestStatus status,
        ApprovalMode mode,
        Map<String, Object> payloadBefore,
        Map<String, Object> payloadAfter,
        String diffSummary,
        List<Map<String, String>> changes,
        String makerUsername,
        String makerRole,
        Instant submittedAt,
        List<ApprovalRecord> approvals,
        List<RejectionRecord> rejections,
        Instant appliedAt,
        String appliedRevisionId,
        Instant expiresAt) {

    public record ApprovalRecord(String checkerUsername, String checkerRole, String comment, Instant approvedAt) {}

    public record RejectionRecord(String checkerUsername, String checkerRole, String reason, Instant rejectedAt) {}

    public boolean isPending() {
        return status == ChangeRequestStatus.PENDING;
    }

    public int approvalCount() {
        return approvals != null ? approvals.size() : 0;
    }
}
