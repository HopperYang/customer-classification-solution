export type CustomerType = 'BASE' | 'RETAIL' | 'PRIVATE';

export type RuleType =
  | 'SCORE_RULE'
  | 'THRESHOLD_RULE'
  | 'ENUM_SCORE_RULE'
  | 'COMPOSITE_SCORE_RULE'
  | 'BLACKLIST_RULE'
  | 'OVERRIDE_RULE';

export interface Segment {
  min: number | null;
  max: number | null;
  minInclusive: boolean;
  maxInclusive: boolean;
  score: number;
}

export interface EnumScore {
  value: string;
  score: number;
}

export interface Rule {
  id: string;
  ruleSetId?: string;
  customerType: CustomerType;
  name: string;
  ruleType: RuleType;
  priority: number;
  enabled: boolean;
  field?: string;
  segments?: Segment[];
  enumScores?: EnumScore[];
  condition?: Record<string, unknown>;
  action?: Record<string, unknown>;
  inheritanceMode?: string;
  baseRuleId?: string;
  ruleCategory?: 'REGULATORY' | 'BUSINESS';
  locked?: boolean;
  description?: string;
  regulationRef?: string;
}

export interface EnumItem {
  code: string;
  labelChinese: string;
  labelEnglish?: string;
  enabled: boolean;
}

export interface RiskLevelConfig {
  riskLevel: string;
  displayName: string;
  displayNameEnglish?: string;
  description: string;
  dailyNonCounterLimit: number;
  singleTransactionLimit: number;
  dailyTransferLimit: number;
  sortOrder: number;
  regulatoryLocked: boolean;
}

export interface FieldSchema {
  fieldKey: string;
  displayName: string;
  dataType: string;
  operators: string[];
  enumValues?: string[];
  enumItems?: EnumItem[];
  valueSource?: string;
}

export interface ValidationIssue {
  path: string;
  ruleId?: string;
  code: string;
  message: string;
  severity: 'error' | 'warning';
}

export interface ValidationResult {
  valid: boolean;
  issues: ValidationIssue[];
}

export interface RuleHit {
  ruleId: string;
  ruleName: string;
  ruleType: string;
  priority: number;
  matched: boolean;
  score: number;
  riskLevelOverride?: string;
  description: string;
}

export interface RatingResponse {
  requestId: string;
  customerId: string;
  customerType: string;
  totalScore: number;
  riskLevel: string;
  transferLimit: number;
  forcedByBlacklist: boolean;
  ruleSetVersion: string;
  cepRecordId?: string;
  ruleHits: RuleHit[];
}

export interface EffectiveRuleSet {
  ruleSet: {
    id: string;
    customerType: CustomerType;
    version: number;
    status: string;
  };
  rules: Rule[];
}

export interface RuleChange {
  field: string;
  label: string;
  oldValue: string;
  newValue: string;
}

export interface RuleRevisionSummary {
  id: string;
  ruleId: string;
  revisionNumber: number;
  changedAt: string;
  changedBy: string;
  changeCount: number;
  summary?: string;
}

export interface RuleRevisionDetail extends RuleRevisionSummary {
  snapshotBefore: Rule;
  snapshotAfter: Rule;
  changes: RuleChange[];
}

export interface RuleRevisionCompare {
  fromRevisionId: string;
  toRevisionId: string;
  fromRevisionNumber: number;
  toRevisionNumber: number;
  changes: RuleChange[];
}

export interface City {
  cityCode: string;
  cityName: string;
  provinceCode?: string;
  provinceName?: string;
}

export interface Branch {
  mscode: string;
  branchName: string;
  cityCode: string;
  address: string;
  businessHours: string;
}

export interface ScoreMappingBand {
  minScore: number;
  maxScore: number;
  riskLevel: string;
  transferLimit: number;
}

export interface ScoreMapping {
  id: string;
  customerType: CustomerType;
  mappings: ScoreMappingBand[];
  defaultRiskLevel: string;
}

export interface ChangeRequest {
  id: string;
  requestType: string;
  targetType: string;
  targetId: string;
  status: string;
  title?: string;
  reason?: string;
  note?: string;
  maker?: { userId?: string; username?: string; submittedAt?: string };
  checker?: { userId?: string; username?: string; reviewedAt?: string; comment?: string };
  /** 字段级差异，供审批对比高亮 */
  changes?: RuleChange[];
  snapshotBefore?: Record<string, unknown>;
  snapshotAfter?: Record<string, unknown>;
  createdAt?: string;
  updatedAt?: string;
  baseVersion?: number;
}

export interface AppNotification {
  id: string;
  type: string;
  changeRequestId?: string;
  title: string;
  audience?: string;
  recipientUserId?: string;
  createdAt?: string;
  read?: boolean;
}

/** BR-005 特殊开户城市强制定级 */
export interface SpecialCityForceConfig {
  ruleId: string;
  cityCodes: string[];
  riskLevel: string;
  enabled: boolean;
  stopFurtherEvaluation: boolean;
  name?: string;
  description?: string;
}
