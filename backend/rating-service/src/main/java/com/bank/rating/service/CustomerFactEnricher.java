package com.bank.rating.service;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * BR-006：由身份证前四位与开户城市码派生 isRemoteAccountOpening。
 */
@Component
public class CustomerFactEnricher {

    public static final String ID_CARD = "idCardNumber";
    public static final String ACCOUNT_OPEN_CITY = "accountOpenCity";
    public static final String HUKOU_CITY = "hukouCityCode";
    public static final String REMOTE_FLAG = "isRemoteAccountOpening";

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
        return out;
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
