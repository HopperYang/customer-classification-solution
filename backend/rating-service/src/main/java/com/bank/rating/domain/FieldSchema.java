package com.bank.rating.domain;

import java.util.List;

public record FieldSchema(
        String fieldKey,
        String displayName,
        String dataType,
        List<String> operators,
        List<String> enumValues,
        List<EnumItem> enumItems,
        String valueSource) {

    /** 启用中的枚举 code 列表（优先 enumItems，否则 enumValues） */
    public List<String> effectiveEnumCodes() {
        if (enumItems != null && !enumItems.isEmpty()) {
            return enumItems.stream().filter(EnumItem::enabled).map(EnumItem::code).toList();
        }
        return enumValues != null ? enumValues : List.of();
    }
}
