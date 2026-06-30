package com.bank.rating.makerchecker.domain;

/**
 * 配置域：每个可写配置页面对应一个域，Maker-Checker 策略按域独立配置。
 */
public enum ConfigDomain {
    RULE("规则", "/rules/:type"),
    FIELD_SCHEMA("字段 Schema", "/admin/field-schemas"),
    SCORE_MAPPING("得分映射", "/admin/score-mappings"),
    RISK_LEVEL("风险等级与额度", "/risk-levels"),
    CLASSIFICATION_CATEGORY("分类分级项", "/admin/classification-categories"),
    RULE_SET("规则集发布", "/rules/:type");

    private final String displayName;
    private final String pageRoute;

    ConfigDomain(String displayName, String pageRoute) {
        this.displayName = displayName;
        this.pageRoute = pageRoute;
    }

    public String displayName() {
        return displayName;
    }

    public String pageRoute() {
        return pageRoute;
    }
}
