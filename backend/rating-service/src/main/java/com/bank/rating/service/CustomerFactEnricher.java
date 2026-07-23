package com.bank.rating.service;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 派生事实：BR-006 异地开户；BR-004 邮箱域名；出生日期 → 年龄。
 */
@Component
public class CustomerFactEnricher {

    public static final String ID_CARD = "idCardNumber";
    public static final String ACCOUNT_OPEN_CITY = "accountOpenCity";
    public static final String HUKOU_CITY = "hukouCityCode";
    public static final String REMOTE_FLAG = "isRemoteAccountOpening";
    public static final String EMAIL = "email";
    public static final String EMAIL_DOMAIN = "emailDomain";
    public static final String DATE_OF_BIRTH = "dateOfBirth";
    public static final String AGE = "age";

    private static final Pattern ISO_DATE = Pattern.compile("^(\\d{4})[-/.]?(\\d{2})[-/.]?(\\d{2})$");
    private static final DateTimeFormatter ISO = DateTimeFormatter.ISO_LOCAL_DATE;

    private final Clock clock;

    public CustomerFactEnricher() {
        this(Clock.systemDefaultZone());
    }

    public CustomerFactEnricher(Clock clock) {
        this.clock = clock;
    }

    public Map<String, Object> enrich(Map<String, Object> facts) {
        Map<String, Object> out = new LinkedHashMap<>(facts != null ? facts : Map.of());
        String idCard = asString(out.get(ID_CARD));
        String openCity = normalizeCityCode(asString(out.get(ACCOUNT_OPEN_CITY)));

        if (idCard != null && idCard.length() >= 4) {
            String hukou = idCard.substring(0, 4);
            out.put(HUKOU_CITY, hukou);
            if (openCity != null) {
                out.put(REMOTE_FLAG, !hukou.equals(openCity));
            }
        }

        String domain = extractEmailDomain(asString(out.get(EMAIL)));
        if (domain != null) {
            out.put(EMAIL_DOMAIN, domain);
        }

        applyAgeFromBirth(out, idCard);
        return out;
    }

    /**
     * 优先用显式出生日期；否则从 18 位身份证第 7–14 位解析。
     * 算出的 age 覆盖入参中的 age，保证规则侧始终用当前日推算结果。
     */
    private void applyAgeFromBirth(Map<String, Object> out, String idCard) {
        LocalDate birth = parseBirthDate(asString(out.get(DATE_OF_BIRTH)));
        if (birth == null) {
            birth = parseBirthFromIdCard(idCard);
            if (birth != null) {
                out.put(DATE_OF_BIRTH, birth.format(ISO));
            }
        }
        if (birth == null) {
            return;
        }
        Integer age = ageInYears(birth, LocalDate.now(clock));
        if (age != null) {
            out.put(AGE, age);
        }
    }

    /** 周岁：未到当年生日则减一岁。 */
    static Integer ageInYears(LocalDate birth, LocalDate today) {
        if (birth == null || today == null || birth.isAfter(today)) {
            return null;
        }
        return Period.between(birth, today).getYears();
    }

    static LocalDate parseBirthDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        Matcher m = ISO_DATE.matcher(trimmed);
        if (m.matches()) {
            try {
                return LocalDate.of(
                        Integer.parseInt(m.group(1)),
                        Integer.parseInt(m.group(2)),
                        Integer.parseInt(m.group(3)));
            } catch (Exception ignored) {
                return null;
            }
        }
        try {
            return LocalDate.parse(trimmed, ISO);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    /** 18 位身份证：第 7–14 位为 YYYYMMDD。 */
    static LocalDate parseBirthFromIdCard(String idCard) {
        if (idCard == null) {
            return null;
        }
        String digits = idCard.replaceAll("\\s", "");
        if (digits.length() < 14) {
            return null;
        }
        return parseBirthDate(digits.substring(6, 14));
    }

    /** 取 @ 后域名并小写；无效邮箱返回 null。 */
    static String extractEmailDomain(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        int at = email.lastIndexOf('@');
        if (at < 0 || at == email.length() - 1) {
            return null;
        }
        String domain = email.substring(at + 1).trim().toLowerCase(Locale.ROOT);
        return domain.isEmpty() ? null : domain;
    }

    static String normalizeCityCode(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String digits = raw.replaceAll("\\D", "");
        if (digits.length() >= 4) {
            return digits.substring(0, 4);
        }
        return raw.trim();
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value).trim();
    }
}
