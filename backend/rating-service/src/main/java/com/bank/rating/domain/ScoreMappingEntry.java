package com.bank.rating.domain;

import java.math.BigDecimal;
import java.util.List;

public record ScoreMappingEntry(int minScore, int maxScore, String riskLevel, BigDecimal transferLimit) {
}
