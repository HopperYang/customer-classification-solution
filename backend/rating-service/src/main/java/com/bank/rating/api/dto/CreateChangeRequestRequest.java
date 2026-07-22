package com.bank.rating.api.dto;

import com.bank.rating.domain.ChangeRequestType;

import java.util.Map;

public record CreateChangeRequestRequest(
        ChangeRequestType requestType,
        String targetId,
        String title,
        String reason,
        Map<String, Object> snapshotAfter) {
}
