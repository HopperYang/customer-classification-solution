import type { Rule, Segment } from '../types';

/** API 可能省略 null 字段，统一转为 null 供校验与保存 */
export function normalizeSegment(seg: Segment): Segment {
  return {
    min: seg.min ?? null,
    max: seg.max ?? null,
    minInclusive: seg.minInclusive ?? true,
    maxInclusive: seg.maxInclusive ?? false,
    score: seg.score,
  };
}

export function normalizeRule(rule: Rule): Rule {
  if (rule.ruleType !== 'THRESHOLD_RULE' || !rule.segments?.length) {
    return rule;
  }
  return { ...rule, segments: rule.segments.map(normalizeSegment) };
}

export function normalizeRules(rules: Rule[]): Rule[] {
  return rules.map(normalizeRule);
}
