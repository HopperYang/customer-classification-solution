package com.bank.rating.api.dto;

public record ValidationIssueDto(
        String path,
        String ruleId,
        String code,
        String message,
        String severity) {
}
