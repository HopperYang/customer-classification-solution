import {
  formatSegmentRange,
  labelEnum,
  ruleCategoryLabels,
  ruleTypeLabels,
} from '../../constants/labels';
import { actionToText, conditionToText } from '../../utils/conditionText';
import type { FieldSchema, Rule } from '../../types';
import ThresholdRuleEditor from '../ThresholdRuleEditor';
import EnumScoreRuleEditor from '../EnumScoreRuleEditor';
import ScoreRuleEditor from '../ScoreRuleEditor';

interface Props {
  rule: Rule;
  schemas: FieldSchema[];
  readOnly?: boolean;
  onChange?: (rule: Rule) => void;
}

export default function RuleDetailPanel({ rule, schemas, readOnly, onChange }: Props) {
  const fieldLabel = schemas.find((s) => s.fieldKey === rule.field)?.displayName ?? rule.field;

  const handleChange = (updated: Rule) => {
    if (!readOnly && onChange) onChange(updated);
  };

  return (
    <div className="rule-detail-panel">
      <dl className="meta-grid">
        <div>
          <dt>规则类型</dt>
          <dd>{ruleTypeLabels[rule.ruleType] ?? rule.ruleType}</dd>
        </div>
        <div>
          <dt>规则分类</dt>
          <dd>
            <span className={`badge ${rule.ruleCategory === 'REGULATORY' ? 'badge-reg' : 'badge-biz'}`}>
              {ruleCategoryLabels[rule.ruleCategory ?? 'BUSINESS'] ?? '业务规则'}
            </span>
          </dd>
        </div>
        {rule.inheritanceMode && (
          <div>
            <dt>继承方式</dt>
            <dd>{rule.inheritanceMode}</dd>
          </div>
        )}
      </dl>

      {rule.ruleType === 'THRESHOLD_RULE' && (
        <section className="rule-section">
          <h4>分段评分设置</h4>
          <p className="muted">按「{fieldLabel}」数值区间给予不同得分</p>
          {readOnly ? (
            <table className="compact-table">
              <thead>
                <tr>
                  <th>数值区间</th>
                  <th>得分</th>
                </tr>
              </thead>
              <tbody>
                {(rule.segments ?? []).map((seg, i) => (
                  <tr key={i}>
                    <td>{formatSegmentRange(seg.min, seg.max)}</td>
                    <td>{seg.score} 分</td>
                  </tr>
                ))}
              </tbody>
            </table>
          ) : (
            <ThresholdRuleEditor rule={rule} schemas={schemas} onChange={handleChange} />
          )}
        </section>
      )}

      {rule.ruleType === 'ENUM_SCORE_RULE' && (
        <section className="rule-section">
          <h4>枚举评分设置</h4>
          <p className="muted">按「{fieldLabel}」不同取值给予不同得分</p>
          {readOnly ? (
            <table className="compact-table">
              <thead>
                <tr>
                  <th>取值</th>
                  <th>得分</th>
                </tr>
              </thead>
              <tbody>
                {(rule.enumScores ?? []).map((entry, i) => (
                  <tr key={i}>
                    <td>{labelEnum(rule.field ?? '', entry.value)}</td>
                    <td>{entry.score} 分</td>
                  </tr>
                ))}
              </tbody>
            </table>
          ) : (
            <EnumScoreRuleEditor rule={rule} schemas={schemas} onChange={handleChange} />
          )}
        </section>
      )}

      {(rule.ruleType === 'SCORE_RULE' ||
        rule.ruleType === 'BLACKLIST_RULE' ||
        rule.ruleType === 'OVERRIDE_RULE') && (
        <section className="rule-section">
          <h4>{rule.ruleType === 'SCORE_RULE' ? '条件得分设置' : '触发条件'}</h4>
          {rule.ruleType === 'SCORE_RULE' && !readOnly ? (
            <ScoreRuleEditor rule={rule} schemas={schemas} onChange={handleChange} />
          ) : (
            <>
              <div className="readable-box">
                {conditionToText(rule.condition as Parameters<typeof conditionToText>[0], schemas)}
              </div>
              <h4>执行动作</h4>
              <div className="readable-box highlight">
                {actionToText(rule.action)}
              </div>
            </>
          )}
          {rule.ruleType === 'BLACKLIST_RULE' && (
            <p className="muted tip">命中后不再继续后续规则计算（监管短路）</p>
          )}
        </section>
      )}
    </div>
  );
}

/** 展示单字段值（结果/只读场景） */
export function formatFieldValue(schema: FieldSchema | undefined, value: unknown): string {
  if (!schema) return String(value ?? '—');
  if (schema.dataType === 'NUMBER' && typeof value === 'number') {
    if (schema.fieldKey === 'annualIncome' || schema.fieldKey === 'privateAum') {
      return `${value.toLocaleString('zh-CN')} 元`;
    }
    if (schema.fieldKey === 'accountAgeYears') return `${value} 年`;
    if (schema.fieldKey === 'age') return `${value} 岁`;
    return String(value);
  }
  return labelEnum(schema.fieldKey, value);
}
