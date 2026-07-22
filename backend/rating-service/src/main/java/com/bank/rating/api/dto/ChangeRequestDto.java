package com.bank.rating.api.dto;

import com.bank.rating.domain.ChangeRequestStatus;
import com.bank.rating.domain.ChangeRequestType;
import com.bank.rating.domain.ChangeTargetType;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record ChangeRequestDto(
        String id,
        ChangeRequestType requestType,
        ChangeTargetType targetType,
        String targetId,
        ChangeRequestStatus status,
        String title,
        String reason,
        Map<String, Object> snapshotBefore,
        Map<String, Object> snapshotAfter,
        List<Map<String, Object>> changes,
        MakerDto maker,
        CheckerDto checker,
        Instant createdAt,
        Instant updatedAt,
        Integer baseVersion,
        String note) {

    public record MakerDto(String userId, String username, Instant submittedAt) {
    }

    public record CheckerDto(String userId, String username, Instant reviewedAt, String comment) {
    }
}
