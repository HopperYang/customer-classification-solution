package com.bank.rating.engine;

import com.bank.rating.domain.EnumScore;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

@Component
public class EnumScoreEvaluator {

    public int evaluate(String value, List<EnumScore> enumScores) {
        EnumScore match = findMatch(value, enumScores);
        return match == null ? 0 : match.score();
    }

    public boolean hasMatch(String value, List<EnumScore> enumScores) {
        return findMatch(value, enumScores) != null;
    }

    public String describeMatch(String value, List<EnumScore> enumScores, String fieldLabel) {
        if (value == null) {
            return fieldLabel + " 无值";
        }
        EnumScore match = findMatch(value, enumScores);
        if (match != null) {
            return fieldLabel + " = " + value + " → " + match.score() + " 分";
        }
        return fieldLabel + " = " + value + " 未配置得分";
    }

    private static EnumScore findMatch(String value, List<EnumScore> enumScores) {
        if (value == null || enumScores == null) {
            return null;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        for (EnumScore entry : enumScores) {
            if (entry.value() != null
                    && normalized.equals(entry.value().trim().toLowerCase(Locale.ROOT))) {
                return entry;
            }
        }
        return null;
    }
}
