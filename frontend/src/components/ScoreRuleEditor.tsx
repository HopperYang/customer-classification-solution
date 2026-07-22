import { labelEnum, operatorLabels } from '../constants/labels';
import type { FieldSchema, Rule } from '../types';
import { applyScoreRuleForm, createDefaultClause, parseScoreRuleForm, type ConditionClause } from '../utils/scoreRuleForm';

interface Props {
  rule: Rule;
  schemas: FieldSchema[];
  onChange: (rule: Rule) => void;
  /** 强制定级场景下隐藏「命中得分」 */
  hideScore?: boolean;
}

function defaultValueForField(schema: FieldSchema | undefined, operator: string): unknown {
  if (!schema) return '';
  if (schema.dataType === 'BOOLEAN') return true;
  if (operator === 'IN' || operator === 'NOT_IN') return schema.enumValues?.slice(0, 1) ?? [];
  if (schema.dataType === 'NUMBER') return 0;
  if (schema.dataType === 'ENUM' && schema.enumValues?.length) return schema.enumValues[0];
  return '';
}

function ConditionValueInput({
  schema,
  operator,
  value,
  onChange,
}: {
  schema: FieldSchema | undefined;
  operator: string;
  value: unknown;
  onChange: (value: unknown) => void;
}) {
  if (!schema) {
    return (
      <input
        type="text"
        value={String(value ?? '')}
        onChange={(e) => onChange(e.target.value)}
      />
    );
  }

  if (operator === 'BETWEEN') {
    const range = Array.isArray(value) ? value : [0, 0];
    return (
      <span className="between-inputs">
        <input
          type="number"
          value={range[0] ?? ''}
          onChange={(e) =>
            onChange([e.target.value === '' ? 0 : Number(e.target.value), range[1] ?? 0])
          }
        />
        <span className="range-sep">至</span>
        <input
          type="number"
          value={range[1] ?? ''}
          onChange={(e) =>
            onChange([range[0] ?? 0, e.target.value === '' ? 0 : Number(e.target.value)])
          }
        />
      </span>
    );
  }

  if ((operator === 'IN' || operator === 'NOT_IN') && schema.enumValues?.length) {
    const selected = Array.isArray(value) ? (value as string[]) : [];
    return (
      <div className="checkbox-group inline-checkboxes">
        {schema.enumValues.map((v) => (
          <label key={v} className="checkbox field-inline">
            <input
              type="checkbox"
              checked={selected.includes(v)}
              onChange={(e) => {
                const next = e.target.checked
                  ? [...selected, v]
                  : selected.filter((x) => x !== v);
                onChange(next);
              }}
            />
            {labelEnum(schema.fieldKey, v)}
          </label>
        ))}
      </div>
    );
  }

  if (schema.dataType === 'BOOLEAN') {
    return (
      <select
        value={String(value === true ? 'true' : value === false ? 'false' : '')}
        onChange={(e) => onChange(e.target.value === 'true')}
      >
        <option value="true">是</option>
        <option value="false">否</option>
      </select>
    );
  }

  if (schema.dataType === 'ENUM' && schema.enumValues?.length) {
    return (
      <select value={String(value ?? '')} onChange={(e) => onChange(e.target.value)}>
        {schema.enumValues.map((v) => (
          <option key={v} value={v}>
            {labelEnum(schema.fieldKey, v)}
          </option>
        ))}
      </select>
    );
  }

  if (schema.dataType === 'NUMBER') {
    return (
      <input
        type="number"
        value={value === undefined || value === null ? '' : Number(value)}
        onChange={(e) => onChange(e.target.value === '' ? undefined : Number(e.target.value))}
      />
    );
  }

  return (
    <input type="text" value={String(value ?? '')} onChange={(e) => onChange(e.target.value)} />
  );
}

export default function ScoreRuleEditor({ rule, schemas, onChange, hideScore }: Props) {
  const form = parseScoreRuleForm(rule);

  const updateForm = (patch: Partial<typeof form>) => {
    onChange(applyScoreRuleForm(rule, { ...form, ...patch }));
  };

  const updateClause = (index: number, patch: Partial<ConditionClause>) => {
    const next = form.clauses.map((clause, i) => {
      if (i !== index) return clause;
      const updated = { ...clause, ...patch };
      if (patch.field && patch.field !== clause.field) {
        const schema = schemas.find((s) => s.fieldKey === patch.field);
        const operator = schema?.operators[0] ?? 'EQ';
        updated.operator = operator;
        updated.value = defaultValueForField(schema, operator);
      }
      if (patch.operator && patch.operator !== clause.operator) {
        const schema = schemas.find((s) => s.fieldKey === updated.field);
        updated.value = defaultValueForField(schema, patch.operator);
      }
      return updated;
    });
    updateForm({ clauses: next });
  };

  const addClause = () => {
    updateForm({ clauses: [...form.clauses, createDefaultClause()] });
  };

  const removeClause = (index: number) => {
    if (form.clauses.length <= 1) return;
    updateForm({ clauses: form.clauses.filter((_, i) => i !== index) });
  };

  return (
    <div className="threshold-editor score-rule-editor">
      <div className="form-row logic-row">
        <label>
          组合方式
          <select
            value={form.logic}
            onChange={(e) => updateForm({ logic: e.target.value as 'AND' | 'OR' })}
          >
            <option value="AND">全部满足 (AND)</option>
            <option value="OR">任一满足 (OR)</option>
          </select>
        </label>
        {!hideScore && (
          <label>
            命中得分
            <input
              type="number"
              value={form.score}
              onChange={(e) => updateForm({ score: Number(e.target.value) })}
            />
          </label>
        )}
      </div>

      <div className="segments">
        <div className="segments-header">
          <span>条件列表</span>
          <button type="button" className="btn-secondary" onClick={addClause}>
            添加条件
          </button>
        </div>

        {form.clauses.map((clause, index) => {
          const schema = schemas.find((s) => s.fieldKey === clause.field);
          const operators = schema?.operators ?? ['EQ'];

          return (
            <div key={index} className="segment-row segment-row-friendly condition-row">
              <label>
                字段
                <select
                  value={clause.field}
                  onChange={(e) => updateClause(index, { field: e.target.value })}
                >
                  {schemas.map((s) => (
                    <option key={s.fieldKey} value={s.fieldKey}>
                      {s.displayName} ({s.fieldKey})
                    </option>
                  ))}
                </select>
              </label>
              <label>
                比较
                <select
                  value={clause.operator}
                  onChange={(e) => updateClause(index, { operator: e.target.value })}
                >
                  {operators.map((op) => (
                    <option key={op} value={op}>
                      {operatorLabels[op] ?? op}
                    </option>
                  ))}
                </select>
              </label>
              <label className="condition-value">
                取值
                <ConditionValueInput
                  schema={schema}
                  operator={clause.operator}
                  value={clause.value}
                  onChange={(value) => updateClause(index, { value })}
                />
              </label>
              <button type="button" className="btn-danger" onClick={() => removeClause(index)}>
                删除
              </button>
            </div>
          );
        })}
      </div>

      <p className="muted tip">
        示例：组合方式选「全部满足」，添加「年龄 &lt; 35」和「职务 = 高级经理」，得分填 5。
      </p>
    </div>
  );
}
