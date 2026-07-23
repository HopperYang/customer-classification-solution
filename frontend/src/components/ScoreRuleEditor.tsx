import { operatorLabels } from '../constants/labels';
import type { FieldSchema, Rule } from '../types';
import { applyScoreRuleForm, createDefaultClause, parseScoreRuleForm, type ConditionClause } from '../utils/scoreRuleForm';
import ConditionValueInput, { defaultValueForField } from './ConditionValueInput';

interface Props {
  rule: Rule;
  schemas: FieldSchema[];
  onChange: (rule: Rule) => void;
  /** 强制定级场景下隐藏「命中得分」 */
  hideScore?: boolean;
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
        单次命中一个得分。多组「年龄×职业→不同分」请用「组合条件得分」规则类型。
      </p>
    </div>
  );
}
