package com.bank.rating.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.Map;

public record RatingRequest(
        @NotBlank String requestId,
        @NotBlank String customerId,
        @NotBlank String customerType,
        @NotNull Map<String, Object> facts) {
}
