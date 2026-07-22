import { useEffect, useMemo, useState } from 'react';
import { api } from '../api/client';
import { labelEnum } from '../constants/labels';
import type { EnumScore, FieldSchema, Rule } from '../types';

interface Props {
  rule: Rule;
  schemas: FieldSchema[];
  onChange: (rule: Rule) => void;
}

function itemLabel(schema: FieldSchema | undefined, code: string, fieldKey: string): string {
  const fromItems = schema?.enumItems?.find((i) => i.code === code);
  if (fromItems?.labelChinese) return fromItems.labelChinese;
  return labelEnum(fieldKey, code);
}

/**
 * 以字段枚举主数据为源展示「枚举 × 得分」；缺省得分按 0，并提示尚未单独配置。
 */
export default function EnumScoreRuleEditor({ rule, schemas, onChange }: Props) {
  const schema = schemas.find((s) => s.fieldKey === rule.field);
  const fieldLabel = schema?.displayName ?? rule.field;
  const enumCodes = useMemo(() => {
    if (schema?.enumItems?.length) {
      return schema.enumItems.filter((i) => i.enabled !== false).map((i) => i.code);
    }
    return schema?.enumValues ?? [];
  }, [schema]);

  const scoreMap = useMemo(() => {
    const map = new Map<string, number>();
    (rule.enumScores ?? []).forEach((e) => map.set(e.value, e.score));
    return map;
  }, [rule.enumScores]);

  const rows: EnumScore[] = useMemo(
    () =>
      enumCodes.map((code) => ({
        value: code,
        score: scoreMap.has(code) ? (scoreMap.get(code) as number) : 0,
      })),
    [enumCodes, scoreMap],
  );

  const [missing, setMissing] = useState<string[]>([]);

  useEffect(() => {
    if (!rule.field) {
      setMissing([]);
      return;
    }
    api
      .missingEnumScores(rule.field, rule.enumScores ?? [])
      .then((res) => setMissing(res.missingCodes))
      .catch(() => setMissing(enumCodes.filter((c) => !scoreMap.has(c))));
  }, [rule.field, rule.enumScores, enumCodes, scoreMap]);

  const syncAll = () => {
    onChange({ ...rule, enumScores: rows });
  };

  const updateScore = (code: string, score: number) => {
    const existing = new Map((rule.enumScores ?? []).map((e) => [e.value, e.score]));
    existing.set(code, score);
    const next = enumCodes.map((c) => ({
      value: c,
      score: existing.has(c) ? (existing.get(c) as number) : 0,
    }));
    onChange({ ...rule, enumScores: next });
  };

  return (
    <div className="threshold-editor enum-score-editor">
      <p className="muted">
        评分字段：<strong>{fieldLabel}</strong>
        。枚举列表来自字段主数据（新增取值请到「字段管理」）。
        <strong>仅调整得分时</strong>：直接改下表数字并保存本规则即可，无需改枚举列表。
      </p>
      {missing.length > 0 && (
        <div className="info-banner">
          以下枚举尚未单独配置得分，引擎将按 <strong>0</strong> 分计算：{missing.join(', ')}
          。点击「同步全部枚举得分」可写入规则。
        </div>
      )}
      <div className="segments">
        <div className="segments-header">
          <span>枚举取值与得分</span>
          <div className="btn-group">
            <button type="button" className="btn-secondary" onClick={syncAll} disabled={enumCodes.length === 0}>
              同步全部枚举得分
            </button>
          </div>
        </div>
        {enumCodes.length === 0 && (
          <p className="muted">该字段尚无启用枚举，请先到字段管理中增加枚举项。</p>
        )}
        {rows.map((entry) => {
          const configured = scoreMap.has(entry.value);
          return (
            <div key={entry.value} className="segment-row segment-row-friendly">
              <span className="enum-label">{itemLabel(schema, entry.value, rule.field ?? '')}</span>
              <span className="enum-code muted">{entry.value}</span>
              {!configured && <span className="badge-warn">未配置→0</span>}
              <label>
                得分
                <input
                  type="number"
                  value={entry.score}
                  onChange={(e) => updateScore(entry.value, Number(e.target.value))}
                />
              </label>
            </div>
          );
        })}
      </div>
    </div>
  );
}
