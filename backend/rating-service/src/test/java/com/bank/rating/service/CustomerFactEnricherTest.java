package com.bank.rating.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CustomerFactEnricherTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    /** 固定「今天」为 2026-07-23，便于周岁断言 */
    private final CustomerFactEnricher enricher = new CustomerFactEnricher(
            Clock.fixed(Instant.parse("2026-07-23T00:00:00Z"), ZONE));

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

    @Test
    void derivesAgeFromDateOfBirth() {
        Map<String, Object> out = enricher.enrich(Map.of("dateOfBirth", "1990-07-23"));
        assertEquals(36, out.get("age"));
    }

    @Test
    void birthdayNotYetReachedThisYear() {
        Map<String, Object> out = enricher.enrich(Map.of("dateOfBirth", "1990-07-24"));
        assertEquals(35, out.get("age"));
    }

    @Test
    void derivesAgeAndBirthFromIdCard() {
        Map<String, Object> out = enricher.enrich(Map.of("idCardNumber", "310101200001011234"));
        assertEquals("2000-01-01", out.get("dateOfBirth"));
        assertEquals(26, out.get("age"));
    }

    @Test
    void explicitBirthOverridesIdCardAndManualAge() {
        Map<String, Object> out = enricher.enrich(Map.of(
                "idCardNumber", "310101200001011234",
                "dateOfBirth", "2010-01-01",
                "age", 99));
        assertEquals(16, out.get("age"));
        assertEquals("2010-01-01", out.get("dateOfBirth"));
    }

    @Test
    void ageInYearsUsesFullYears() {
        assertEquals(0, CustomerFactEnricher.ageInYears(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 7, 23)));
        assertNull(CustomerFactEnricher.ageInYears(
                LocalDate.of(2027, 1, 1), LocalDate.of(2026, 7, 23)));
    }
}
