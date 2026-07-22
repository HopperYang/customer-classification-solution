package com.bank.rating.security;

/** 本系统标准 authority（SSO/AD 映射外置，只消费 token 中的声明）。
 * 监管规则与业务规则均走 MAKER/CHECKER，不另设监管编辑 authority。 */
public final class RatingAuthorities {

    public static final String MAKER = "RATING_CONFIG_MAKER";
    public static final String CHECKER = "RATING_CONFIG_CHECKER";
    public static final String VIEWER = "RATING_CONFIG_VIEWER";
    public static final String ADMIN = "RATING_CONFIG_ADMIN";

    private RatingAuthorities() {
    }
}
