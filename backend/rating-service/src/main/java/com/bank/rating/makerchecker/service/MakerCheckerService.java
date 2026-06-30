package com.bank.rating.makerchecker.service;

import com.bank.rating.makerchecker.domain.ChangeRequest;
import com.bank.rating.makerchecker.domain.ConfigDomain;
import com.bank.rating.makerchecker.domain.ChangeOperation;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Maker-Checker 编排服务接口。MC-2 起实现完整状态机与 CEP 持久化。
 */
public interface MakerCheckerService {

    ChangeRequest submit(
            ConfigDomain domain,
            ChangeOperation operation,
            String resourceId,
            String resourceLabel,
            Map<String, Object> payloadAfter,
            String comment);

    ChangeRequest approve(String changeRequestId, String comment);

    ChangeRequest reject(String changeRequestId, String reason);

    ChangeRequest withdraw(String changeRequestId);

    Optional<ChangeRequest> findPending(ConfigDomain domain, String resourceId);

    List<ChangeRequest> listPending(ConfigDomain domain);

    List<ChangeRequest> listMine();

    long countPendingForChecker();
}
