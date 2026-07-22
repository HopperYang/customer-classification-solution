package com.bank.rating.api.dto;

import com.bank.rating.domain.NotificationType;

import java.time.Instant;

public record NotificationDto(
        String id,
        NotificationType type,
        String changeRequestId,
        String title,
        boolean read,
        Instant createdAt) {
}
