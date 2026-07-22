package com.bank.rating.service;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CustomerFactEnricherTest {

    private final CustomerFactEnricher enricher = new CustomerFactEnricher();

    @Test
    void marksRemoteWhenHukouDiffersFromOpenCity() {
        Map<String, Object> out = enricher.enrich(Map.of(
                "idCardNumber", "310101199001011234",
                "accountOpenCity", "4401"));
        assertEquals("3101", out.get("hukouCityCode"));
        assertEquals(true, out.get("isRemoteAccountOpening"));
    }

    @Test
    void marksLocalWhenSamePrefix() {
        Map<String, Object> out = enricher.enrich(Map.of(
                "idCardNumber", "440301199001011234",
                "accountOpenCity", "4403"));
        assertEquals(false, out.get("isRemoteAccountOpening"));
    }

    @Test
    void normalizesSixDigitOpenCity() {
        Map<String, Object> out = enricher.enrich(Map.of(
                "idCardNumber", "110101199001011234",
                "accountOpenCity", "110105"));
        assertEquals(false, out.get("isRemoteAccountOpening"));
    }

    @Test
    void extractsEmailDomainLowercase() {
        Map<String, Object> out = enricher.enrich(Map.of("email", "User@Gmail.COM"));
        assertEquals("gmail.com", out.get("emailDomain"));
    }
}
