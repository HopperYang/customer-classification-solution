package com.bank.rating.domain;

public record EnumScore(String value, int score) {

    /** 未命中任一显式枚举时的默认兜底项（UI 展示为「其他」）。 */
    public static final String DEFAULT_VALUE = "__DEFAULT__";

    public static boolean isDefault(String value) {
        return DEFAULT_VALUE.equals(value);
    }

    public boolean isDefault() {
        return isDefault(value);
    }
}
