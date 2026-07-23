import type { Rule } from '../types';
import type { ConditionClause } from './scoreRuleForm';

export interface CompositeScoreRow {
  label: string;
  score: number;
  clauses: ConditionClause[];
}

export interface CompositeScoreForm {
  rows: CompositeScoreRow[];
}

export function createDefaultAgeJobRow(): CompositeScoreRow {
  return {
    label: '年龄×职业',
    score: 0,
    clauses: [
      { field: 'age', operator: 'BETWEEN', value: [18, 30] },
      { field: 'jobTitle', operator: 'EQ', value: 'STUDENT' },
    ],
  };
}

export function parseCompositeScoreForm(rule: Rule): CompositeScoreForm {
  const condition = rule.condition as Record<string, unknown> | undefined;
  if (!condition || condition.type !== 'COMPOSITE_ROWS') {
    return { rows: [createDefaultAgeJobRow()] };
  }
  const rawRows = (condition.rows as Record<string, unknown>[]) ?? [];
  const rows = rawRows.map((row) => {
    const clausesRaw = (row.clauses as Record<string, unknown>[]) ?? [];
    const clauses: ConditionClause[] = clausesRaw.map((c) => ({
      field: String(c.field ?? ''),
      operator: String(c.operator ?? 'EQ'),
      value: c.value,
    }));
    return {
      label: String(row.label ?? ''),
      score: typeof row.score === 'number' ? row.score : Number(row.score ?? 0),
      clauses: clauses.length >= 2 ? clauses : createDefaultAgeJobRow().clauses,
    };
  });
  return { rows: rows.length > 0 ? rows : [createDefaultAgeJobRow()] };
}

export function applyCompositeScoreForm(rule: Rule, form: CompositeScoreForm): Rule {
  return {
    ...rule,
    condition: {
      type: 'COMPOSITE_ROWS',
      rows: form.rows.map((row) => ({
        label: row.label,
        score: row.score,
        clauses: row.clauses.map((c) => ({
          field: c.field,
          operator: c.operator,
          value: c.value,
        })),
      })),
    },
    action: { type: 'ADD_SCORE' },
  };
}

export function buildNewCompositeScoreRule(ruleSetId: string, name = '组合条件得分'): Rule {
  const id = `rule_combo_${Date.now().toString(36)}`;
  return applyCompositeScoreForm(
    {
      id,
      ruleSetId,
      customerType: 'BASE',
      name,
      ruleType: 'COMPOSITE_SCORE_RULE',
      priority: 300,
      enabled: true,
      ruleCategory: 'BUSINESS',
      locked: false,
      description: '多字段组合（如年龄区间 + 职业）命中时按首条匹配行加分',
    },
    { rows: [createDefaultAgeJobRow()] },
  );
}
