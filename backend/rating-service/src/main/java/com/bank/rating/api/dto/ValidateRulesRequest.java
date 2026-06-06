package com.bank.rating.api.dto;

import com.bank.rating.domain.Rule;

import java.util.List;

public record ValidateRulesRequest(String customerType, List<Rule> rules) {
}
