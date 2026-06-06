package com.bank.rating.domain;

import java.util.List;
import java.util.Map;

public record Segment(
        Double min,
        Double max,
        boolean minInclusive,
        boolean maxInclusive,
        int score) {
}
