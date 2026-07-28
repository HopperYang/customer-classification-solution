import { z } from 'zod';
import type { EnumScore, FieldSchema, Rule, Segment, ValidationIssue, ValidationResult } from '../types';
import { normalizeRule, normalizeSegment } from '../utils/segment';

const nullableNumber = z
  .number()
  .nullish()
  .transform((value) => (value === undefined ? null : value));

const segmentSchema = z
  .object({
    min: nullableNumber,
    max: nullableNumber,
    minInclusive: z.boolean().optional().default(true),
    maxInclusive: z.boolean().optional().default(false),
    score: z.number().int(),
  })
  .refine((s) => s.min !== null || s.max !== null, { message: '分段至少指定 min 或 max' });

const baseRuleSchema = z.object({
  id: z.string().min(1),
  name: z.string().min(1, '规则名称不能为空'),
  ruleType: z.enum([
    'SCORE_RULE',
    'THRESHOLD_RULE',
    'ENUM_SCORE_RULE',
    'COMPOSITE_SCORE_RULE',
    'BLACKLIST_RULE',
    'OVERRIDE_RULE',
  ]),
  priority: z.number().int().min(0),
  enabled: z.boolean(),
  customerType: z.enum(['BASE', 'RETAIL', 'PRIVATE']),
});

export function validateSegments(segments: Segment[], pathPrefix: string): ValidationIssue[] {
  const issues: ValidationIssue[] = [];
  const normalized = segments.map(normalizeSegment);
  if (normalized.length === 0) {
    issues.push({
      path: `${pathPrefix}.segments`,
      code: 'REQUIRED',
      message: '分段规则至少需要一个分段',
      severity: 'error',
    });
    return issues;
  }

  const sorted = [...normalized].sort(
    (a, b) => (a.min ?? -Infinity) - (b.min ?? -Infinity),
  );

  sorted.forEach((seg, i) => {
    if (seg.min !== null && seg.max !== null && seg.min >= seg.max) {
      issues.push({
        path: `${pathPrefix}.segments[${i}]`,
        code: 'INVALID_RANGE',
        message: 'min 必须小于 max',
        severity: 'error',
      });
    }
    if (i > 0) {
      const prev = sorted[i - 1];
      const prevEnd = prev.max ?? Infinity;
      const currStart = seg.min ?? -Infinity;
      if (currStart < prevEnd) {
        issues.push({
          path: `${pathPrefix}.segments[${i}]`,
          code: 'SEGMENT_OVERLAP',
          message: '分段与上一段重叠',
          severity: 'error',
        });
      }
    }
  });

  return issues;
}

export function validateEnumScores(enumScores: EnumScore[], pathPrefix: string): ValidationIssue[] {
  const issues: ValidationIssue[] = [];
  if (enumScores.length === 0) {
    issues.push({
      path: `${pathPrefix}.enumScores`,
      code: 'REQUIRED',
      message: '枚举评分规则至少需要一个取值配置',
      severity: 'error',
    });
    return issues;
  }

  const seen = new Set<string>();
  let hasDefault = false;
  enumScores.forEach((entry, i) => {
    if (!entry.value) {
      issues.push({
        path: `${pathPrefix}.enumScores[${i}].value`,
        code: 'REQUIRED',
        message: '枚举值不能为空',
        severity: 'error',
      });
    } else if (seen.has(entry.value)) {
      issues.push({
        path: `${pathPrefix}.enumScores[${i}].value`,
        code: 'DUPLICATE',
        message: `枚举值重复: ${entry.value}`,
        severity: 'error',
      });
    } else {
      seen.add(entry.value);
      if (entry.value === '__DEFAULT__') hasDefault = true;
    }
  });

  if (!hasDefault) {
    issues.push({
      path: `${pathPrefix}.enumScores`,
      code: 'MISSING_DEFAULT',
      message: '枚举评分规则须包含「其他」默认项',
      severity: 'error',
    });
  }

  return issues;
}

function validateScoreRuleCondition(
  condition: Record<string, unknown>,
  schemas: FieldSchema[],
  pathPrefix: string,
): ValidationIssue[] {
  const issues: ValidationIssue[] = [];
  const schemaMap = new Map(schemas.map((s) => [s.fieldKey, s]));

  const validateCompare = (node: Record<string, unknown>, idx: string) => {
    const field = String(node.field ?? '');
    if (!field || !schemaMap.has(field)) {
      issues.push({
        path: `${pathPrefix}.condition${idx}.field`,
        code: 'UNKNOWN_FIELD',
        message: `未知字段: ${field || '(空)'}`,
        severity: 'error',
      });
    }
    if (!node.operator) {
      issues.push({
        path: `${pathPrefix}.condition${idx}.operator`,
        code: 'REQUIRED',
        message: '请选择比较运算符',
        severity: 'error',
      });
    }
    const op = String(node.operator ?? '');
    if ((op === 'IN' || op === 'NOT_IN') && (!Array.isArray(node.value) || node.value.length === 0)) {
      issues.push({
        path: `${pathPrefix}.condition${idx}.value`,
        code: 'REQUIRED',
        message: '「属于」条件至少选择一个取值',
        severity: 'error',
      });
    } else if (node.value === undefined || node.value === null || node.value === '') {
      issues.push({
        path: `${pathPrefix}.condition${idx}.value`,
        code: 'REQUIRED',
        message: '请填写比较取值',
        severity: 'error',
      });
    }
  };

  if (condition.type === 'COMPARE') {
    validateCompare(condition, '');
    return issues;
  }

  if (condition.type === 'AND' || condition.type === 'OR') {
    const children = (condition.children as Record<string, unknown>[]) ?? [];
    if (children.length === 0) {
      issues.push({
        path: `${pathPrefix}.condition.children`,
        code: 'REQUIRED',
        message: '至少需要一个条件',
        severity: 'error',
      });
      return issues;
    }
    children.forEach((child, i) => {
      if (child.type !== 'COMPARE') {
        issues.push({
          path: `${pathPrefix}.condition.children[${i}]`,
          code: 'UNSUPPORTED',
          message: '暂仅支持平铺的条件组合，不支持嵌套逻辑',
          severity: 'error',
        });
      } else {
        validateCompare(child, `.children[${i}]`);
      }
    });
    return issues;
  }

  issues.push({
    path: `${pathPrefix}.condition`,
    code: 'UNSUPPORTED',
    message: '不支持的条件结构',
    severity: 'error',
  });
  return issues;
}

export function validateRuleLocally(
  rule: Rule,
  schemas: FieldSchema[],
  path: string,
): ValidationIssue[] {
  const issues: ValidationIssue[] = [];
  const parsed = baseRuleSchema.safeParse(rule);
  if (!parsed.success) {
    parsed.error.issues.forEach((err) => {
      issues.push({
        path: `${path}.${String(err.path[0] ?? 'rule')}`,
        code: 'SCHEMA',
        message: err.message,
        severity: 'error',
      });
    });
    return issues;
  }

  if (rule.ruleType === 'THRESHOLD_RULE') {
    const schema = schemas.find((s) => s.fieldKey === rule.field);
    if (!schema) {
      issues.push({
        path: `${path}.field`,
        code: 'UNKNOWN_FIELD',
        message: `未知字段: ${rule.field}`,
        severity: 'error',
      });
    }
    if (rule.segments) {
      const normalizedSegments = rule.segments.map(normalizeSegment);
      normalizedSegments.forEach((seg, i) => {
        const result = segmentSchema.safeParse(seg);
        if (!result.success) {
          issues.push({
            path: `${path}.segments[${i}]`,
            code: 'SCHEMA',
            message: result.error.issues[0]?.message ?? '分段格式错误',
            severity: 'error',
          });
        }
      });
      issues.push(...validateSegments(normalizedSegments, path));
    }
  }

  if (rule.ruleType === 'ENUM_SCORE_RULE') {
    const schema = schemas.find((s) => s.fieldKey === rule.field);
    if (!schema) {
      issues.push({
        path: `${path}.field`,
        code: 'UNKNOWN_FIELD',
        message: `未知字段: ${rule.field}`,
        severity: 'error',
      });
    }
    if (rule.enumScores) {
      issues.push(...validateEnumScores(rule.enumScores, path));
    }
  }

  if (rule.ruleType === 'SCORE_RULE') {
    if (!rule.condition) {
      issues.push({
        path: `${path}.condition`,
        code: 'REQUIRED',
        message: '条件不能为空',
        severity: 'error',
      });
    } else {
      issues.push(...validateScoreRuleCondition(rule.condition, schemas, path));
    }
    if (rule.action?.type !== 'ADD_SCORE' || rule.action.score == null) {
      issues.push({
        path: `${path}.action.score`,
        code: 'REQUIRED',
        message: '请设置命中得分',
        severity: 'error',
      });
    }
  }

  if (rule.ruleType === 'COMPOSITE_SCORE_RULE') {
    const condition = rule.condition;
    if (!condition || condition.type !== 'COMPOSITE_ROWS') {
      issues.push({
        path: `${path}.condition`,
        code: 'REQUIRED',
        message: '组合规则须配置组合行',
        severity: 'error',
      });
    } else {
      const rows = (condition.rows as Record<string, unknown>[]) ?? [];
      if (rows.length === 0) {
        issues.push({
          path: `${path}.condition.rows`,
          code: 'REQUIRED',
          message: '至少配置一行组合条件',
          severity: 'error',
        });
      }
      rows.forEach((row, i) => {
        const clauses = (row.clauses as Record<string, unknown>[]) ?? [];
        if (clauses.length < 2) {
          issues.push({
            path: `${path}.condition.rows[${i}].clauses`,
            code: 'TOO_FEW',
            message: '组合行至少需要两个条件（如年龄+职业）',
            severity: 'error',
          });
        }
        clauses.forEach((clause, j) => {
          const field = String(clause.field ?? '');
          if (!schemas.some((s) => s.fieldKey === field)) {
            issues.push({
              path: `${path}.condition.rows[${i}].clauses[${j}].field`,
              code: 'UNKNOWN_FIELD',
              message: `未知字段: ${field}`,
              severity: 'error',
            });
          }
        });
        if (row.score == null || Number.isNaN(Number(row.score))) {
          issues.push({
            path: `${path}.condition.rows[${i}].score`,
            code: 'REQUIRED',
            message: '组合行须设置得分',
            severity: 'error',
          });
        }
      });
    }
  }

  if (rule.ruleType === 'BLACKLIST_RULE') {
    if (!rule.condition) {
      issues.push({
        path: `${path}.condition`,
        code: 'REQUIRED',
        message: '条件不能为空',
        severity: 'error',
      });
    }
    if (!rule.action?.riskLevel) {
      issues.push({
        path: `${path}.action`,
        code: 'REQUIRED',
        message: '黑名单规则必须指定强制风险等级',
        severity: 'error',
      });
    }
  }

  return issues;
}

export function validateRulesLocally(rules: Rule[], schemas: FieldSchema[]): ValidationResult {
  const normalizedRules = rules.map(normalizeRule);
  const issues = normalizedRules.flatMap((rule, i) =>
    validateRuleLocally(rule, schemas, `rules[${i}]`),
  );
  if (normalizedRules.filter((r) => r.enabled).length === 0) {
    issues.push({
      path: 'rules',
      code: 'NO_ENABLED_RULE',
      message: '至少需要一条启用的规则',
      severity: 'error',
    });
  }
  return {
    valid: !issues.some((i) => i.severity === 'error'),
    issues,
  };
}
