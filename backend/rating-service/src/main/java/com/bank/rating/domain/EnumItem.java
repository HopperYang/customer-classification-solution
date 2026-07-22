package com.bank.rating.domain;

/**
 * 动态枚举项（字段主数据）。code 参与规则与事实匹配；展示名供业务配置 UI。
 */
public record EnumItem(
        String code,
        String labelChinese,
        String labelEnglish,
        boolean enabled) {

    public static EnumItem ofCode(String code) {
        return new EnumItem(code, code, code, true);
    }
}
