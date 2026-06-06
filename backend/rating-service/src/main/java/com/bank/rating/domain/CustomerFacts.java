package com.bank.rating.domain;

import java.util.Map;

public record CustomerFacts(String customerId, CustomerType customerType, Map<String, Object> facts) {
}
