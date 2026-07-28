import {
  formatSegmentRange,
  labelEnum,
  operatorLabels,
  ruleEffectClassLabels,
  ruleTypeLabels,
} from '../../constants/labels';
import { actionToText, conditionToText } from '../../utils/conditionText';
import { parseCompositeScoreForm } from '../../utils/compositeScoreForm';
import { ruleEffectClass } from '../../utils/ruleEffectClass';
import type { FieldSchema, Rule } from '../../types';
import ThresholdRuleEditor from '../ThresholdRuleEditor';
import EnumScoreRuleEditor from '../EnumScoreRuleEditor';
import DomainScoreRuleEditor from '../DomainScoreRuleEditor';
import ForceLevelRuleEditor from '../ForceLevelRuleEditor';
import ScoreRuleEditor from '../ScoreRuleEditor';
import CompositeScoreRuleEditor from '../CompositeScoreRuleEditor';

interface Props {
  rule: Rule;
  schemas: FieldSchema[];
  readOnly?: boolean;
  onChange?: (rule: Rule) => void;
}

function compositeRowSummary(rule: Rule, schemas: FieldSchema[]): string[] {
  const form = parseCompositeScoreForm(rule);
  return form.rows.map((row) => {
    const clauses = row.clauses
      .map((c) => {
        const name = schemas.find((s) => s.fieldKey === c.field)?.displayName ?? c.field;
        const op = operatorLabels[c.operator] ?? c.operator;
        return `${name} ${op} ${labelEnum(c.field, c.value)}`;
      })
      .join(' 且 ');
    return `${row.label || '组合'}：${clauses} → ${row.score} 分`;
  });
}

export default function RuleDetailPanel({ rule, schemas, readOnly, onChange }: Props) {
  const fieldLabel = schemas.find((s) => s.fieldKey === rule.field)?.displayName ?? rule.field;
  const effect = ruleEffectClass(rule.ruleType);

  const handleChange = (updated: Rule) => {
    if (!readOnly && onChange) onChange(updated);
  };

  return (
    <div className="rule-detail-panel">
      <dl className="meta-grid">
        <div>
          <dt>规则分类</dt>
          <dd>
            <span className={`badge ${effect === 'FORCE_LEVEL' ? 'badge-force' : 'badge-score'}`}>
              {ruleEffectClassLabels[effect]}
            </span>
          </dd>
        </div>
        <div>
          <dt>规则形态</dt>
          <dd>{ruleTypeLabels[rule.ruleType] ?? rule.ruleType}</dd>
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
          <h4>{rule.field === 'emailDomain' ? '邮箱域名得分表' : '枚举评分设置'}</h4>
          <p className="muted">
            {rule.field === 'emailDomain'
              ? '按邮箱域名（@ 之后）配置得分；可新增如 microsoft.com → 0'
              : `按「${fieldLabel}」不同取值给予不同得分`}
          </p>
          {readOnly ? (
            <table className="enum-score-table">
              <thead>
                <tr>
                  <th className="col-label">
                    {rule.field === 'emailDomain' ? '域名' : '枚举取值'}
                  </th>
                  {rule.field !== 'emailDomain' && <th className="col-code">编码</th>}
                  <th className="col-score">得分</th>
                </tr>
              </thead>
              <tbody>
                {(rule.enumScores ?? []).map((entry, i) => (
                  <tr key={i} className={entry.value === '__DEFAULT__' ? 'row-default' : undefined}>
                    <td className="col-label">
                      {entry.value === '__DEFAULT__'
                        ? '其他（未匹配默认）'
                        : rule.field === 'emailDomain'
                          ? entry.value
                          : (() => {
                              const schema = schemas.find((s) => s.fieldKey === rule.field);
                              const fromItems = schema?.enumItems?.find((it) => it.code === entry.value);
                              return fromItems?.labelChinese || labelEnum(rule.field ?? '', entry.value);
                            })()}
                    </td>
                    {rule.field !== 'emailDomain' && (
                      <td className="col-code">
                        <code>{entry.value === '__DEFAULT__' ? '默认' : entry.value}</code>
                      </td>
                    )}
                    <td className="col-score">{entry.score} 分</td>
                  </tr>
                ))}
              </tbody>
            </table>
          ) : rule.field === 'emailDomain' ? (
            <DomainScoreRuleEditor rule={rule} onChange={handleChange} />
          ) : (
            <EnumScoreRuleEditor rule={rule} schemas={schemas} onChange={handleChange} />
          )}
        </section>
      )}

      {rule.ruleType === 'COMPOSITE_SCORE_RULE' && (
        <section className="rule-section">
          <h4>组合条件得分</h4>
          <p className="muted">多字段同时满足时按首条匹配行加分（如年龄区间 + 职业）</p>
          {readOnly ? (
            <ul className="readable-box">
              {compositeRowSummary(rule, schemas).map((line, i) => (
                <li key={i}>{line}</li>
              ))}
            </ul>
          ) : (
            <CompositeScoreRuleEditor rule={rule} schemas={schemas} onChange={handleChange} />
          )}
        </section>
      )}

      {(rule.ruleType === 'SCORE_RULE' ||
        rule.ruleType === 'BLACKLIST_RULE' ||
        rule.ruleType === 'OVERRIDE_RULE') && (
        <section className="rule-section">
          <h4>
            {rule.ruleType === 'SCORE_RULE'
              ? '条件得分设置'
              : '强制定级设置'}
          </h4>
          {rule.ruleType === 'SCORE_RULE' && !readOnly ? (
            <ScoreRuleEditor rule={rule} schemas={schemas} onChange={handleChange} />
          ) : (rule.ruleType === 'BLACKLIST_RULE' || rule.ruleType === 'OVERRIDE_RULE') &&
            !readOnly ? (
            <ForceLevelRuleEditor rule={rule} schemas={schemas} onChange={handleChange} />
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
            <p className="muted tip">命中后可短路后续规则计算（见上方开关）</p>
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
