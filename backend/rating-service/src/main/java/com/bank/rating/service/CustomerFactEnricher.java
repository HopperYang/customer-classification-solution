package com.bank.rating.service;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 派生事实：BR-006 异地开户；BR-004 邮箱域名。
 */
@Component
public class CustomerFactEnricher {

    public static final String ID_CARD = "idCardNumber";
    public static final String ACCOUNT_OPEN_CITY = "accountOpenCity";
    public static final String HUKOU_CITY = "hukouCityCode";
    public static final String REMOTE_FLAG = "isRemoteAccountOpening";
    public static final String EMAIL = "email";
    public static final String EMAIL_DOMAIN = "emailDomain";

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
        return out;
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
