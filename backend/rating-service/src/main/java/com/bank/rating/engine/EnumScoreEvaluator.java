package com.bank.rating.engine;

import com.bank.rating.domain.EnumScore;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class EnumScoreEvaluator {

    public int evaluate(String value, List<EnumScore> enumScores) {
        if (value == null || enumScores == null) {
            return 0;
        }
        for (EnumScore entry : enumScores) {
            if (value.equals(entry.value())) {
                return entry.score();
            }
        }
        return 0;
    }

    public boolean hasMatch(String value, List<EnumScore> enumScores) {
        if (value == null || enumScores == null) {
            return false;
        }
        return enumScores.stream().anyMatch(e -> value.equals(e.value()));
    }

    public String describeMatch(String value, List<EnumScore> enumScores, String fieldLabel) {
        if (value == null) {
            return fieldLabel + " 无值";
        }
        int score = evaluate(value, enumScores);
        if (score > 0 || hasMatch(value, enumScores)) {
            return fieldLabel + " = " + value + " → " + score + " 分";
        }
        return fieldLabel + " = " + value + " 未配置得分";
    }
}
