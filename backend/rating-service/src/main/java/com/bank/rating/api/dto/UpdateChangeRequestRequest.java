package com.bank.rating.api.dto;

import java.util.Map;

public record UpdateChangeRequestRequest(
        String title,
        String reason,
        Map<String, Object> snapshotAfter) {
}
