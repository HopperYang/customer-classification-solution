/** 业务人员可读的中文标签映射 */

export const customerTypeLabels: Record<string, string> = {
  BASE: '统一规则',
  RETAIL: '零售银行',
  PRIVATE: '私人银行',
};

/** 试算/评级可选客户类型（BR-009：规则统一，仅映射分轨） */
export const ratingCustomerTypes = ['RETAIL', 'PRIVATE'] as const;

export const ruleTypeLabels: Record<string, string> = {
  THRESHOLD_RULE: '分段评分',
  ENUM_SCORE_RULE: '枚举评分',
  SCORE_RULE: '条件得分',
  COMPOSITE_SCORE_RULE: '组合条件得分',
  BLACKLIST_RULE: '强制定级',
  OVERRIDE_RULE: '强制覆盖',
};

/** 按命中效果分类（规则页筛选/展示用） */
export const ruleEffectClassLabels: Record<string, string> = {
  FORCE_LEVEL: '强制定级',
  SCORE: '计分规则',
};

/** @deprecated 历史 ruleCategory；界面改用 ruleEffectClassLabels */
export const ruleCategoryLabels: Record<string, string> = {
  REGULATORY: '强制定级',
  BUSINESS: '计分规则',
};

export const operatorLabels: Record<string, string> = {
  EQ: '等于',
  NE: '不等于',
  GT: '大于',
  GTE: '大于等于',
  LT: '小于',
  LTE: '小于等于',
  BETWEEN: '介于',
  IN: '属于',
  NOT_IN: '不属于',
  CONTAINS: '包含',
};

export const enumValueLabels: Record<string, Record<string, string>> = {
  gender: { MALE: '男', FEMALE: '女', OTHER: '其他' },
  jobTitle: {
    GENERAL_MANAGER: '总经理',
    DIRECTOR: '董事/总监',
    SENIOR_MANAGER: '高级经理',
    EMPLOYEE: '普通员工',
    SELF_EMPLOYED: '自由职业',
    STUDENT: '学生',
    RETIRED: '退休',
    OTHER: '其他',
  },
  companySize: {
    MICRO: '微型企业',
    SMALL: '小型企业',
    MEDIUM: '中型企业',
    LARGE: '大型企业',
    ENTERPRISE: '集团/超大型',
  },
  regionCode: { SH: '上海', BJ: '北京', GZ: '广州', SZ: '深圳', OTHER: '其他' },
  kycLevel: { BASIC: '基础', STANDARD: '标准', ENHANCED: '增强' },
  nationalityRisk: { LOW: '低风险', MEDIUM: '中风险', HIGH: '高风险', PROHIBITED: '禁止类' },
  LOCAL_REGULATION_CHECK: {
    涉及: '涉及',
    未涉及: '未涉及',
    其他: '其他',
  },
  blacklistRegions: {
    SH_REGULATORY: '上海监管名单',
    BJ_REGULATORY: '北京监管名单',
    FATF_GREY: 'FATF 灰名单',
    FATF_BLACK: 'FATF 黑名单',
  },
  industryCode: {
    PUBLIC_SECTOR: '公共事业/政府',
    FINANCE: '金融同业',
    IT: '信息技术',
    MANUFACTURING: '制造业',
    REAL_ESTATE: '房地产',
    RETAIL_SERVICE: '商贸服务',
    CASH_INTENSIVE: '现金密集型',
    GAMBLING_CRYPTO: '博彩/虚拟资产',
    OTHER: '其他',
  },
};

export const fieldGroups: { title: string; fields: string[] }[] = [
  { title: '基本信息', fields: ['gender', 'dateOfBirth', 'age', 'idCardNumber', 'email'] },
  { title: '开户与地域', fields: ['accountOpenCity', 'regionCode'] },
  { title: '职业与收入', fields: ['jobTitle', 'companySize', 'industryCode', 'annualIncome', 'isSalaryAccount'] },
  { title: '账户与合规', fields: ['accountAgeYears', 'kycLevel', 'kycExpiredDays', 'nationalityRisk'] },
  { title: '征信与交易', fields: ['creditOverdueCount', 'monthlyNonCounterTxCount', 'hasAbnormalTransaction'] },
  { title: '监管标识', fields: ['LOCAL_REGULATION_CHECK', 'isRegulatoryBlacklist', 'isSanctionList', 'isJudicialFreeze', 'isPep', 'isSeriousViolation', 'blacklistRegions'] },
  { title: '私人银行', fields: ['privateAum'] },
];

export function labelEnum(fieldKey: string, value: unknown): string {
  if (value == null || value === '') return '—';
  if (Array.isArray(value)) {
    return value.map((v) => labelEnum(fieldKey, v)).join('、');
  }
  const map = enumValueLabels[fieldKey];
  const key = String(value);
  return map?.[key] ?? key;
}

export function formatMoney(value: number): string {
  return `${value.toLocaleString('zh-CN')} 元`;
}

export function formatSegmentRange(min: number | null, max: number | null): string {
  const left = min == null ? '不限' : String(min);
  const right = max == null ? '不限' : String(max);
  return `[${left} , ${right})`;
}
