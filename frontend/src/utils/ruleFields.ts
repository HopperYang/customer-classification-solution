import type { Rule } from '../types';

interface ConditionNode {
  field?: string;
  children?: ConditionNode[];
  child?: ConditionNode;
  rows?: Array<{ clauses?: ConditionNode[] }>;
}

export function extractRuleFieldKeys(rule: Rule): string[] {
  const keys = new Set<string>();
  if (rule.field) {
    keys.add(rule.field);
  }
  if (rule.condition) {
    collectConditionFields(rule.condition as ConditionNode, keys);
  }
  return [...keys];
}

function collectConditionFields(node: ConditionNode, keys: Set<string>) {
  if (node.field) {
    keys.add(node.field);
  }
  node.children?.forEach((child) => collectConditionFields(child, keys));
  if (node.child) {
    collectConditionFields(node.child, keys);
  }
  node.rows?.forEach((row) => {
    row.clauses?.forEach((clause) => collectConditionFields(clause, keys));
  });
}

export function formatRuleKeyWithFields(ruleKey: string, fieldKeys: string[]): string {
  if (fieldKeys.length === 0) {
    return ruleKey;
  }
  return [ruleKey, ...fieldKeys].join(' - ');
}

export function formatRuleFieldKeys(rule: Rule): string {
  return formatRuleKeyWithFields(rule.id, extractRuleFieldKeys(rule));
}
