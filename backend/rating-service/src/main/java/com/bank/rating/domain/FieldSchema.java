package com.bank.rating.domain;

import java.util.List;
import java.util.Map;

public record FieldSchema(
        String fieldKey,
        String displayName,
        String dataType,
        List<String> operators,
        List<String> enumValues,
        String valueSource) {
}
