import type { Rule, RuleType } from '../types';

/** 按命中效果分类：强制定级 vs 计分（与 REGULATORY/BUSINESS 来源分类解耦） */
export type RuleEffectClass = 'FORCE_LEVEL' | 'SCORE';

const FORCE_LEVEL_TYPES: RuleType[] = ['BLACKLIST_RULE', 'OVERRIDE_RULE'];

export function ruleEffectClass(ruleType: string): RuleEffectClass {
  return FORCE_LEVEL_TYPES.includes(ruleType as RuleType) ? 'FORCE_LEVEL' : 'SCORE';
}

export function isForceLevelRule(rule: Pick<Rule, 'ruleType'>): boolean {
  return ruleEffectClass(rule.ruleType) === 'FORCE_LEVEL';
}
