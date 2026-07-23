import { labelEnum, operatorLabels } from '../constants/labels';
import type { FieldSchema } from '../types';

interface ConditionNode {
  type?: string;
  field?: string;
  operator?: string;
  value?: unknown;
  children?: ConditionNode[];
  child?: ConditionNode;
  rows?: Array<{ label?: string; score?: number; clauses?: ConditionNode[] }>;
}

export function conditionToText(
  node: ConditionNode | undefined,
  schemas: FieldSchema[],
): string {
  if (!node?.type) return '未设置条件';

  const fieldName = (key?: string) =>
    schemas.find((s) => s.fieldKey === key)?.displayName ?? key ?? '';

  const formatValue = (field?: string, value?: unknown): string => {
    if (field && typeof value === 'boolean') return value ? '是' : '否';
    if (Array.isArray(value)) return value.map((v) => formatValue(field, v)).join(', ');
    if (field) return labelEnum(field, value);
    return String(value ?? '');
  };

  switch (node.type) {
    case 'AND':
      return (node.children ?? [])
        .map((c) => conditionToText(c, schemas))
        .join(' 且 ');
    case 'OR':
      return (node.children ?? [])
        .map((c) => conditionToText(c, schemas))
        .join(' 或 ');
    case 'NOT':
      return `非（${conditionToText(node.child, schemas)}）`;
    case 'COMPARE': {
      const op = operatorLabels[node.operator ?? ''] ?? node.operator;
      const val = formatValue(node.field, node.value);
      return `【${fieldName(node.field)}】${op} ${val}`;
    }
    case 'COMPOSITE_ROWS':
      return (node.rows ?? [])
        .map((row, i) => {
          const clauses = (row.clauses ?? [])
            .map((c) => {
              const op = operatorLabels[c.operator ?? ''] ?? c.operator;
              return `【${fieldName(c.field)}】${op} ${formatValue(c.field, c.value)}`;
            })
            .join(' 且 ');
          return `${row.label || `行${i + 1}`}（${clauses} → ${row.score ?? 0}分）`;
        })
        .join('；');
    default:
      return '未知条件';
  }
}

export function actionToText(action: Record<string, unknown> | undefined): string {
  if (!action?.type) return '—';
  if (action.type === 'ADD_SCORE') {
    return `加 ${action.score ?? 0} 分`;
  }
  if (action.type === 'FORCE_RISK_LEVEL') {
    const level = action.riskLevel ?? '—';
    const limit = action.transferLimit != null ? Number(action.transferLimit).toLocaleString('zh-CN') : '—';
    return `强制风险等级：${level}，非柜面转账上限 ${limit} 元`;
  }
  return String(action.type);
}
