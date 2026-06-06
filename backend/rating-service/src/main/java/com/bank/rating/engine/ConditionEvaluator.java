package com.bank.rating.engine;

import com.bank.rating.domain.CustomerFacts;
import com.bank.rating.domain.Segment;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class ConditionEvaluator {

    public boolean matches(Map<String, Object> condition, CustomerFacts facts) {
        if (condition == null || condition.isEmpty()) {
            return false;
        }
        String type = (String) condition.get("type");
        return switch (type) {
            case "COMPARE" -> evaluateCompare(condition, facts);
            case "AND" -> evaluateAnd(condition, facts);
            case "OR" -> evaluateOr(condition, facts);
            case "NOT" -> evaluateNot(condition, facts);
            default -> false;
        };
    }

    @SuppressWarnings("unchecked")
    private boolean evaluateAnd(Map<String, Object> node, CustomerFacts facts) {
        List<Map<String, Object>> children = (List<Map<String, Object>>) node.get("children");
        if (children == null) {
            return false;
        }
        return children.stream().allMatch(child -> matches(child, facts));
    }

    @SuppressWarnings("unchecked")
    private boolean evaluateOr(Map<String, Object> node, CustomerFacts facts) {
        List<Map<String, Object>> children = (List<Map<String, Object>>) node.get("children");
        if (children == null) {
            return false;
        }
        return children.stream().anyMatch(child -> matches(child, facts));
    }

    @SuppressWarnings("unchecked")
    private boolean evaluateNot(Map<String, Object> node, CustomerFacts facts) {
        Map<String, Object> child = (Map<String, Object>) node.get("child");
        return child != null && !matches(child, facts);
    }

    private boolean evaluateCompare(Map<String, Object> node, CustomerFacts facts) {
        String field = (String) node.get("field");
        String operator = (String) node.get("operator");
        Object expected = node.get("value");
        Object actual = facts.facts().get(field);

        if (actual == null) {
            return false;
        }

        return switch (operator) {
            case "EQ" -> equals(actual, expected);
            case "NE" -> !equals(actual, expected);
            case "GT" -> toDouble(actual) > toDouble(expected);
            case "GTE" -> toDouble(actual) >= toDouble(expected);
            case "LT" -> toDouble(actual) < toDouble(expected);
            case "LTE" -> toDouble(actual) <= toDouble(expected);
            case "BETWEEN" -> inBetween(actual, expected);
            case "IN" -> inCollection(actual, expected);
            case "NOT_IN" -> !inCollection(actual, expected);
            case "CONTAINS" -> contains(actual, expected);
            default -> false;
        };
    }

    @SuppressWarnings("unchecked")
    private boolean inBetween(Object actual, Object expected) {
        if (!(expected instanceof List<?> range) || range.size() < 2) {
            return false;
        }
        double value = toDouble(actual);
        return value >= toDouble(range.get(0)) && value <= toDouble(range.get(1));
    }

    @SuppressWarnings("unchecked")
    private boolean inCollection(Object actual, Object expected) {
        if (expected instanceof List<?> list) {
            return list.stream().anyMatch(item -> equals(actual, item));
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private boolean contains(Object actual, Object expected) {
        if (actual instanceof List<?> list) {
            return list.stream().anyMatch(item -> equals(item, expected));
        }
        if (actual instanceof String str && expected instanceof String needle) {
            return str.contains(needle);
        }
        return equals(actual, expected);
    }

    private boolean equals(Object a, Object b) {
        if (a instanceof Number na && b instanceof Number nb) {
            return Double.compare(na.doubleValue(), nb.doubleValue()) == 0;
        }
        return String.valueOf(a).equals(String.valueOf(b));
    }

    private double toDouble(Object value) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        return Double.parseDouble(value.toString());
    }
}
