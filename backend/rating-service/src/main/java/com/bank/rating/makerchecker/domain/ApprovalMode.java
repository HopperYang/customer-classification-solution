package com.bank.rating.makerchecker.domain;

/**
 * SUBMIT_THEN_APPLY — 单条变更提交后审批，通过即写 ACTIVE。
 * DRAFT_THEN_PUBLISH — 变更写入 DRAFT，审批通过后切换 ACTIVE 指针。
 * DISABLED — 不启用 Maker-Checker，直通写库（开发/灰度用）。
 */
public enum ApprovalMode {
    SUBMIT_THEN_APPLY,
    DRAFT_THEN_PUBLISH,
    DISABLED
}
