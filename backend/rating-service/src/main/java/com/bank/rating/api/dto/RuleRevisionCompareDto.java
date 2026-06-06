package com.bank.rating.api.dto;

import java.util.List;

public record RuleRevisionCompareDto(
        String fromRevisionId,
        String toRevisionId,
        int fromRevisionNumber,
        int toRevisionNumber,
        List<RuleChangeDto> changes) {
}
