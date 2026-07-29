package com.bank.rating.makerchecker.handler;

import com.bank.rating.api.dto.RuleChangeDto;
import com.bank.rating.makerchecker.domain.ChangeOperation;
import com.bank.rating.makerchecker.domain.ChangeRequest;
import com.bank.rating.makerchecker.domain.ConfigDomain;

import java.util.List;
import java.util.Map;

/**
 * 配置域变更处理器：校验、diff、落库由各域实现，MakerCheckerService 统一编排。
 */
public interface ConfigChangeHandler {

    ConfigDomain domain();

    Map<String, Object> loadCurrentSnapshot(String resourceId);

    void validate(ChangeOperation operation, Map<String, Object> payloadAfter);

    List<RuleChangeDto> diff(Map<String, Object> before, Map<String, Object> after);

    ApplyResult apply(ChangeRequest request);

    record ApplyResult(String appliedResourceId, String revisionId, String message) {}
}
