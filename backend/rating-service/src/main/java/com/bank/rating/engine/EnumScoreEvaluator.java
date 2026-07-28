package com.bank.rating.engine;

import com.bank.rating.domain.EnumScore;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

@Component
public class EnumScoreEvaluator {

    public int evaluate(String value, List<EnumScore> enumScores) {
        EnumScore match = resolve(value, enumScores);
        return match == null ? 0 : match.score();
    }

    /** 精确命中或落到默认「其他」均视为已匹配。 */
    public boolean hasMatch(String value, List<EnumScore> enumScores) {
        return resolve(value, enumScores) != null;
    }

    public String describeMatch(String value, List<EnumScore> enumScores, String fieldLabel) {
        if (value == null) {
            return fieldLabel + " 无值";
        }
        EnumScore exact = findExact(value, enumScores);
        if (exact != null) {
            return fieldLabel + " = " + value + " → " + exact.score() + " 分";
        }
        EnumScore fallback = findDefault(enumScores);
        if (fallback != null) {
            return fieldLabel + " = " + value + " → 其他（默认） " + fallback.score() + " 分";
        }
        return fieldLabel + " = " + value + " 未配置得分";
    }

    private static EnumScore resolve(String value, List<EnumScore> enumScores) {
        EnumScore exact = findExact(value, enumScores);
        if (exact != null) {
            return exact;
        }
        return findDefault(enumScores);
    }

    private static EnumScore findExact(String value, List<EnumScore> enumScores) {
        if (value == null || enumScores == null) {
            return null;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        for (EnumScore entry : enumScores) {
            if (entry == null || entry.isDefault() || entry.value() == null) {
                continue;
            }
            if (normalized.equals(entry.value().trim().toLowerCase(Locale.ROOT))) {
                return entry;
            }
        }
        return null;
    }

    private static EnumScore findDefault(List<EnumScore> enumScores) {
        if (enumScores == null) {
            return null;
        }
        for (EnumScore entry : enumScores) {
            if (entry != null && entry.isDefault()) {
                return entry;
            }
        }
        return null;
    }
}
