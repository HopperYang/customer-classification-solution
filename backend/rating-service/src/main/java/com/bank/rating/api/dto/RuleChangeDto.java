package com.bank.rating.api.dto;

public record RuleChangeDto(String field, String label, String oldValue, String newValue) {
}
