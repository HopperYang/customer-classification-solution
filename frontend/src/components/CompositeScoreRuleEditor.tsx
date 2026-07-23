import { operatorLabels } from '../constants/labels';
import type { FieldSchema, Rule } from '../types';
import {
  applyCompositeScoreForm,
  createDefaultAgeJobRow,
  parseCompositeScoreForm,
  type CompositeScoreRow,
} from '../utils/compositeScoreForm';
import type { ConditionClause } from '../utils/scoreRuleForm';
import ConditionValueInput, { defaultValueForField } from './ConditionValueInput';

interface Props {
  rule: Rule;
  schemas: FieldSchema[];
  onChange: (rule: Rule) => void;
}

export default function CompositeScoreRuleEditor({ rule, schemas, onChange }: Props) {
  const form = parseCompositeScoreForm(rule);

  const commit = (rows: CompositeScoreRow[]) => {
    onChange(applyCompositeScoreForm(rule, { rows }));
  };

  const updateRow = (index: number, patch: Partial<CompositeScoreRow>) => {
    commit(form.rows.map((row, i) => (i === index ? { ...row, ...patch } : row)));
  };

  const updateClause = (rowIndex: number, clauseIndex: number, patch: Partial<ConditionClause>) => {
    const row = form.rows[rowIndex];
    const clauses = row.clauses.map((clause, i) => {
      if (i !== clauseIndex) return clause;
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
    updateRow(rowIndex, { clauses });
  };

  const addClause = (rowIndex: number) => {
    const row = form.rows[rowIndex];
    updateRow(rowIndex, {
      clauses: [...row.clauses, { field: 'age', operator: 'GTE', value: 18 }],
    });
  };

  const removeClause = (rowIndex: number, clauseIndex: number) => {
    const row = form.rows[rowIndex];
    if (row.clauses.length <= 2) return;
    updateRow(rowIndex, { clauses: row.clauses.filter((_, i) => i !== clauseIndex) });
  };

  return (
    <div className="threshold-editor composite-score-editor">
      <p className="muted tip">
        每一行是一组「全部满足」的条件；按从上到下匹配，命中首行即加该行得分。典型用法：年龄区间 +
        职业。
      </p>

      <div className="segments-header">
        <span>组合行</span>
        <button
          type="button"
          className="btn-secondary"
          onClick={() => commit([...form.rows, createDefaultAgeJobRow()])}
        >
          添加组合行
        </button>
      </div>

      {form.rows.map((row, rowIndex) => (
        <div key={rowIndex} className="composite-row panel-nested">
          <div className="form-row logic-row">
            <label>
              行说明
              <input
                value={row.label}
                onChange={(e) => updateRow(rowIndex, { label: e.target.value })}
                placeholder="如：青年学生"
              />
            </label>
            <label>
              命中得分
              <input
                type="number"
                value={row.score}
                onChange={(e) => updateRow(rowIndex, { score: Number(e.target.value) })}
              />
            </label>
            <button
              type="button"
              className="btn-danger"
              disabled={form.rows.length <= 1}
              onClick={() => commit(form.rows.filter((_, i) => i !== rowIndex))}
            >
              删除行
            </button>
          </div>

          <div className="segments-header">
            <span>条件（须全部满足）</span>
            <button type="button" className="btn-secondary" onClick={() => addClause(rowIndex)}>
              添加条件
            </button>
          </div>

          {row.clauses.map((clause, clauseIndex) => {
            const schema = schemas.find((s) => s.fieldKey === clause.field);
            const operators = schema?.operators ?? ['EQ'];
            return (
              <div key={clauseIndex} className="segment-row segment-row-friendly condition-row">
                <label>
                  字段
                  <select
                    value={clause.field}
                    onChange={(e) => updateClause(rowIndex, clauseIndex, { field: e.target.value })}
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
                    onChange={(e) =>
                      updateClause(rowIndex, clauseIndex, { operator: e.target.value })
                    }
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
                    onChange={(value) => updateClause(rowIndex, clauseIndex, { value })}
                  />
                </label>
                <button
                  type="button"
                  className="btn-danger"
                  disabled={row.clauses.length <= 2}
                  onClick={() => removeClause(rowIndex, clauseIndex)}
                >
                  删除
                </button>
              </div>
            );
          })}
        </div>
      ))}
    </div>
  );
}
