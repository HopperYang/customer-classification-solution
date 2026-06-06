package com.bank.rating.api.dto;

import java.util.List;

public record ValidationResultDto(boolean valid, List<ValidationIssueDto> issues) {
}
