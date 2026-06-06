import type { Rule } from '../types';

export interface ConditionClause {
  field: string;
  operator: string;
  value: unknown;
}

export interface ScoreRuleForm {
  logic: 'AND' | 'OR';
  clauses: ConditionClause[];
  score: number;
}

function extractClause(node: Record<string, unknown>): ConditionClause {
  return {
    field: String(node.field ?? ''),
    operator: String(node.operator ?? 'EQ'),
    value: node.value,
  };
}

const defaultClause = (): ConditionClause => ({
  field: 'age',
  operator: 'LT',
  value: 35,
});

export function createDefaultClause(): ConditionClause {
  return defaultClause();
}

export function parseScoreRuleForm(rule: Rule): ScoreRuleForm {
  const scoreRaw = rule.action?.score;
  const score =
    typeof scoreRaw === 'number' ? scoreRaw : scoreRaw != null ? Number(scoreRaw) : 0;
  const condition = rule.condition as Record<string, unknown> | undefined;

  if (!condition?.type) {
    return { logic: 'AND', clauses: [defaultClause()], score };
  }

  if (condition.type === 'COMPARE') {
    return { logic: 'AND', clauses: [extractClause(condition)], score };
  }

  if (condition.type === 'AND' || condition.type === 'OR') {
    const children = (condition.children as Record<string, unknown>[]) ?? [];
    const clauses = children.filter((c) => c.type === 'COMPARE').map(extractClause);
    return {
      logic: condition.type,
      clauses: clauses.length > 0 ? clauses : [defaultClause()],
      score,
    };
  }

  return { logic: 'AND', clauses: [defaultClause()], score };
}

export function buildScoreRuleFromForm(form: ScoreRuleForm): {
  condition: Record<string, unknown>;
  action: Record<string, unknown>;
} {
  const compareNodes = form.clauses.map((clause) => ({
    type: 'COMPARE',
    field: clause.field,
    operator: clause.operator,
    value: clause.value,
  }));

  let condition: Record<string, unknown>;
  if (compareNodes.length === 1) {
    condition = compareNodes[0];
  } else {
    condition = { type: form.logic, children: compareNodes };
  }

  return {
    condition,
    action: { type: 'ADD_SCORE', score: form.score },
  };
}

export function applyScoreRuleForm(rule: Rule, form: ScoreRuleForm): Rule {
  const { condition, action } = buildScoreRuleFromForm(form);
  return { ...rule, condition, action };
}
