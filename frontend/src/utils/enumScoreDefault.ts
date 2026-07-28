/** 枚举得分默认兜底项（引擎未精确匹配时使用；UI 展示「其他」） */
export const ENUM_SCORE_DEFAULT = '__DEFAULT__';

export function isEnumScoreDefault(value: string | undefined | null): boolean {
  return value === ENUM_SCORE_DEFAULT;
}
