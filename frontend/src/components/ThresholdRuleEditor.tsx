import { formatSegmentRange } from '../constants/labels';
import type { FieldSchema, Rule, Segment } from '../types';

interface Props {
  rule: Rule;
  schemas: FieldSchema[];
  onChange: (rule: Rule) => void;
}

export default function ThresholdRuleEditor({ rule, schemas, onChange }: Props) {
  const segments = rule.segments ?? [];
  const fieldLabel = schemas.find((s) => s.fieldKey === rule.field)?.displayName ?? rule.field;

  const updateSegment = (index: number, patch: Partial<Segment>) => {
    const next = segments.map((seg, i) => (i === index ? { ...seg, ...patch } : seg));
    onChange({ ...rule, segments: next });
  };

  const addSegment = () => {
    onChange({
      ...rule,
      segments: [
        ...segments,
        { min: 0, max: null, minInclusive: true, maxInclusive: false, score: 0 },
      ],
    });
  };

  const removeSegment = (index: number) => {
    onChange({ ...rule, segments: segments.filter((_, i) => i !== index) });
  };

  return (
    <div className="threshold-editor">
      <p className="muted">
        评分字段：<strong>{fieldLabel}</strong>
        。按数值区间打分（如年龄、年收入）：可增删改区间边界，也可<strong>仅调整某段得分</strong>。
      </p>
      <div className="segments">
        <div className="segments-header">
          <span>区间与得分</span>
          <button type="button" className="btn-secondary" onClick={addSegment}>
            添加区间
          </button>
        </div>
        {segments.length === 0 && <p className="muted">暂无区间，请点击「添加区间」</p>}
        {segments.map((seg, index) => (
          <div key={index} className="segment-row segment-row-friendly">
            <label>
              下限
              <input
                type="number"
                placeholder="不限"
                value={seg.min ?? ''}
                onChange={(e) =>
                  updateSegment(index, {
                    min: e.target.value === '' ? null : Number(e.target.value),
                  })
                }
              />
            </label>
            <span className="range-sep">至</span>
            <label>
              上限
              <input
                type="number"
                placeholder="不限"
                value={seg.max ?? ''}
                onChange={(e) =>
                  updateSegment(index, {
                    max: e.target.value === '' ? null : Number(e.target.value),
                  })
                }
              />
            </label>
            <span className="range-preview">{formatSegmentRange(seg.min, seg.max)}</span>
            <label>
              得分
              <input
                type="number"
                value={seg.score}
                onChange={(e) => updateSegment(index, { score: Number(e.target.value) })}
              />
            </label>
            <button type="button" className="btn-danger" onClick={() => removeSegment(index)}>
              删除
            </button>
          </div>
        ))}
      </div>
    </div>
  );
}
