import { labelEnum } from '../constants/labels';
import type { EnumScore, FieldSchema, Rule } from '../types';

interface Props {
  rule: Rule;
  schemas: FieldSchema[];
  onChange: (rule: Rule) => void;
}

export default function EnumScoreRuleEditor({ rule, schemas, onChange }: Props) {
  const enumScores = rule.enumScores ?? [];
  const schema = schemas.find((s) => s.fieldKey === rule.field);
  const fieldLabel = schema?.displayName ?? rule.field;

  const updateScore = (index: number, score: number) => {
    const next = enumScores.map((entry, i) => (i === index ? { ...entry, score } : entry));
    onChange({ ...rule, enumScores: next });
  };

  const addEntry = () => {
    const used = new Set(enumScores.map((e) => e.value));
    const nextValue = schema?.enumValues?.find((v) => !used.has(v));
    if (!nextValue) return;
    onChange({
      ...rule,
      enumScores: [...enumScores, { value: nextValue, score: 0 }],
    });
  };

  const removeEntry = (index: number) => {
    onChange({ ...rule, enumScores: enumScores.filter((_, i) => i !== index) });
  };

  const addAllFromSchema = () => {
    if (!schema?.enumValues) return;
    const existing = new Map(enumScores.map((e) => [e.value, e.score]));
    const next: EnumScore[] = schema.enumValues.map((value) => ({
      value,
      score: existing.get(value) ?? 0,
    }));
    onChange({ ...rule, enumScores: next });
  };

  return (
    <div className="threshold-editor enum-score-editor">
      <p className="muted">
        评分字段：<strong>{fieldLabel}</strong>
      </p>
      <div className="segments">
        <div className="segments-header">
          <span>枚举取值与得分</span>
          <div className="btn-group">
            {schema?.enumValues && (
              <button type="button" className="btn-secondary" onClick={addAllFromSchema}>
                填充全部枚举
              </button>
            )}
            <button type="button" className="btn-secondary" onClick={addEntry}>
              添加取值
            </button>
          </div>
        </div>
        {enumScores.length === 0 && <p className="muted">暂无配置，请点击「添加取值」或「填充全部枚举」</p>}
        {enumScores.map((entry, index) => (
          <div key={entry.value} className="segment-row segment-row-friendly">
            <span className="enum-label">{labelEnum(rule.field ?? '', entry.value)}</span>
            <span className="enum-code muted">{entry.value}</span>
            <label>
              得分
              <input
                type="number"
                value={entry.score}
                onChange={(e) => updateScore(index, Number(e.target.value))}
              />
            </label>
            <button type="button" className="btn-danger" onClick={() => removeEntry(index)}>
              删除
            </button>
          </div>
        ))}
      </div>
    </div>
  );
}
