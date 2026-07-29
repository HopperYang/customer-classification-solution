export type ConfigDomain =
  | 'RULE'
  | 'FIELD_SCHEMA'
  | 'SCORE_MAPPING'
  | 'RISK_LEVEL'
  | 'CLASSIFICATION_CATEGORY'
  | 'RULE_SET';

export type ApprovalMode = 'SUBMIT_THEN_APPLY' | 'DRAFT_THEN_PUBLISH' | 'DISABLED';

export type ChangeRequestStatus =
  | 'DRAFT'
  | 'PENDING'
  | 'APPROVED'
  | 'APPLIED'
  | 'REJECTED'
  | 'WITHDRAWN'
  | 'EXPIRED'
  | 'APPLY_FAILED';

export type ChangeOperation = 'CREATE' | 'UPDATE' | 'DELETE';

export interface ApprovalPolicyView {
  domain: ConfigDomain;
  enabled: boolean;
  makerRoles: string[];
  checkerRoles: string[];
  requiredApprovals: number;
  allowSelfApproval: boolean;
  mode: ApprovalMode;
  pageRoute: string;
  displayName: string;
  /** 当前登录用户是否可提交 */
  canSubmit: boolean;
  /** 当前登录用户是否可审批该域 */
  canApprove: boolean;
}

export interface ChangeRequestView {
  id: string;
  domain: ConfigDomain;
  operation: ChangeOperation;
  resourceId: string;
  resourceLabel: string;
  status: ChangeRequestStatus;
  mode: ApprovalMode;
  diffSummary: string;
  makerUsername: string;
  submittedAt: string;
  changes: Array<{ field: string; label: string; oldValue: string; newValue: string }>;
}

export interface SubmitChangeRequest {
  domain: ConfigDomain;
  operation: ChangeOperation;
  resourceId: string;
  resourceLabel?: string;
  payloadAfter: Record<string, unknown>;
  comment?: string;
}

/** 页面级 Maker-Checker 能力，由 useMakerChecker(domain) 返回 */
export interface MakerCheckerCapabilities {
  policy: ApprovalPolicyView | null;
  loading: boolean;
  /** 是否走审批流（mode !== DISABLED 且 enabled） */
  requiresApproval: boolean;
  canSubmit: boolean;
  canApprove: boolean;
  pendingForResource: ChangeRequestView | null;
  submitChange: (payload: SubmitChangeRequest) => Promise<ChangeRequestView>;
}
