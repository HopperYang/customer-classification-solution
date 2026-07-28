import { useEffect, useMemo, useState } from 'react';
import { api } from '../api/client';
import { labelEnum } from '../constants/labels';
import type { EnumScore, FieldSchema, Rule } from '../types';
import { ENUM_SCORE_DEFAULT, isEnumScoreDefault } from '../utils/enumScoreDefault';

interface Props {
  rule: Rule;
  schemas: FieldSchema[];
  onChange: (rule: Rule) => void;
}

function itemLabel(schema: FieldSchema | undefined, code: string, fieldKey: string): string {
  if (isEnumScoreDefault(code)) return '其他';
  const fromItems = schema?.enumItems?.find((i) => i.code === code);
  if (fromItems?.labelChinese) return fromItems.labelChinese;
  return labelEnum(fieldKey, code);
}

function withDefaultRow(scores: EnumScore[], defaultScore = 0): EnumScore[] {
  const without = scores.filter((e) => !isEnumScoreDefault(e.value));
  const existing = scores.find((e) => isEnumScoreDefault(e.value));
  return [...without, { value: ENUM_SCORE_DEFAULT, score: existing?.score ?? defaultScore }];
}

/**
 * 以字段枚举主数据为源展示「枚举 × 得分」；末行固定「其他」默认分，未匹配时走该分。
 */
export default function EnumScoreRuleEditor({ rule, schemas, onChange }: Props) {
  const schema = schemas.find((s) => s.fieldKey === rule.field);
  const fieldLabel = schema?.displayName ?? rule.field;
  const enumCodes = useMemo(() => {
    if (schema?.enumItems?.length) {
      return schema.enumItems
        .filter((i) => i.enabled !== false && !isEnumScoreDefault(i.code))
        .map((i) => i.code);
    }
    return (schema?.enumValues ?? []).filter((c) => !isEnumScoreDefault(c));
  }, [schema]);

  const scoreMap = useMemo(() => {
    const map = new Map<string, number>();
    (rule.enumScores ?? []).forEach((e) => map.set(e.value, e.score));
    return map;
  }, [rule.enumScores]);

  const defaultScore = scoreMap.get(ENUM_SCORE_DEFAULT) ?? 0;

  const rows: EnumScore[] = useMemo(
    () =>
      withDefaultRow(
        enumCodes.map((code) => ({
          value: code,
          score: scoreMap.has(code) ? (scoreMap.get(code) as number) : defaultScore,
        })),
        defaultScore,
      ),
    [enumCodes, scoreMap, defaultScore],
  );

  const [missing, setMissing] = useState<string[]>([]);

  useEffect(() => {
    if (!rule.field) {
      setMissing([]);
      return;
    }
    api
      .missingEnumScores(rule.field, rule.enumScores ?? [])
      .then((res) => setMissing(res.missingCodes.filter((c) => !isEnumScoreDefault(c))))
      .catch(() => setMissing(enumCodes.filter((c) => !scoreMap.has(c))));
  }, [rule.field, rule.enumScores, enumCodes, scoreMap]);

  // 打开规则时若缺少默认项，自动补上（分数先 0，业务可改）
  useEffect(() => {
    const hasDefault = (rule.enumScores ?? []).some((e) => isEnumScoreDefault(e.value));
    if (!hasDefault && (rule.enumScores?.length ?? 0) >= 0) {
      onChange({ ...rule, enumScores: withDefaultRow(rule.enumScores ?? [], 0) });
    }
    // 仅在缺少默认项时补齐
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [rule.id]);

  const commitScores = (nextExplicit: Map<string, number>, defScore: number) => {
    const next = enumCodes.map((c) => ({
      value: c,
      score: nextExplicit.has(c) ? (nextExplicit.get(c) as number) : defScore,
    }));
    onChange({
      ...rule,
      enumScores: [...next, { value: ENUM_SCORE_DEFAULT, score: defScore }],
    });
  };

  const syncAll = () => {
    const existing = new Map((rule.enumScores ?? []).map((e) => [e.value, e.score]));
    commitScores(existing, defaultScore);
  };

  const updateScore = (code: string, score: number) => {
    const existing = new Map((rule.enumScores ?? []).map((e) => [e.value, e.score]));
    existing.set(code, score);
    const def = isEnumScoreDefault(code) ? score : defaultScore;
    commitScores(existing, def);
  };

  return (
    <div className="threshold-editor enum-score-editor">
      <p className="muted">
        评分字段：<strong>{fieldLabel}</strong>
        。枚举列表来自字段主数据（新增取值请到「字段管理」）。
        末行<strong>其他</strong>为默认分：未匹配到上表任一取值时使用该分。
      </p>
      {missing.length > 0 && (
        <div className="info-banner">
          以下枚举尚未单独配置得分，将按「其他」默认分（当前 {defaultScore}）计算：
          {missing.map((code) => itemLabel(schema, code, rule.field ?? '')).join('、')}
          。也可点「同步全部枚举得分」为每项写入当前分值。
        </div>
      )}

      <div className="enum-score-toolbar">
        <span className="enum-score-toolbar-title">枚举取值与得分</span>
        <button
          type="button"
          className="btn-secondary"
          onClick={syncAll}
          disabled={enumCodes.length === 0}
        >
          同步全部枚举得分
        </button>
      </div>

      {enumCodes.length === 0 && !(rule.enumScores ?? []).length ? (
        <p className="muted">该字段尚无启用枚举，请先到字段管理中增加枚举项。</p>
      ) : (
        <table className="enum-score-table">
          <thead>
            <tr>
              <th className="col-label">枚举取值</th>
              <th className="col-code">编码</th>
              <th className="col-score">得分</th>
              <th className="col-status">状态</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((entry) => {
              const isDefault = isEnumScoreDefault(entry.value);
              const configured = scoreMap.has(entry.value);
              return (
                <tr
                  key={entry.value}
                  className={
                    isDefault ? 'row-default' : configured ? undefined : 'row-unconfigured'
                  }
                >
                  <td className="col-label">
                    {itemLabel(schema, entry.value, rule.field ?? '')}
                    {isDefault && <span className="muted">（未匹配默认）</span>}
                  </td>
                  <td className="col-code">
                    <code>{isDefault ? '默认' : entry.value}</code>
                  </td>
                  <td className="col-score">
                    <input
                      type="number"
                      className="score-input"
                      value={entry.score}
                      aria-label={`${itemLabel(schema, entry.value, rule.field ?? '')} 得分`}
                      onChange={(e) => updateScore(entry.value, Number(e.target.value))}
                    />
                  </td>
                  <td className="col-status">
                    {isDefault ? (
                      <span className="status-ok">默认</span>
                    ) : configured ? (
                      <span className="status-ok">已配置</span>
                    ) : (
                      <span className="badge-warn">未配置→其他</span>
                    )}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      )}
    </div>
  );
}
