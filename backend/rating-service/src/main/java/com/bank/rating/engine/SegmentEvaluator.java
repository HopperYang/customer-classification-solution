package com.bank.rating.engine;

import com.bank.rating.domain.Segment;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class SegmentEvaluator {

    public int evaluate(Number value, List<Segment> segments) {
        if (value == null || segments == null) {
            return 0;
        }
        double numeric = value.doubleValue();
        for (Segment segment : segments) {
            if (inRange(numeric, segment)) {
                return segment.score();
            }
        }
        return 0;
    }

    public String describeMatch(Number value, List<Segment> segments, String field) {
        if (value == null || segments == null) {
            return field + " 无值";
        }
        double numeric = value.doubleValue();
        for (Segment segment : segments) {
            if (inRange(numeric, segment)) {
                return field + " " + value + " → 分段 [" + formatBound(segment.min())
                        + "," + formatBound(segment.max()) + ")";
            }
        }
        return field + " " + value + " 未匹配任何分段";
    }

    private boolean inRange(double value, Segment segment) {
        boolean aboveMin = segment.min() == null
                || (segment.minInclusive() ? value >= segment.min() : value > segment.min());
        boolean belowMax = segment.max() == null
                || (segment.maxInclusive() ? value <= segment.max() : value < segment.max());
        return aboveMin && belowMax;
    }

    private String formatBound(Double bound) {
        return bound == null ? "∞" : String.valueOf(bound.intValue());
    }
}
