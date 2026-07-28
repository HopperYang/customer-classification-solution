import { useEffect, useState } from 'react';
import type { EnumScore, Rule } from '../types';
import { ENUM_SCORE_DEFAULT, isEnumScoreDefault } from '../utils/enumScoreDefault';

interface Props {
  rule: Rule;
  onChange: (rule: Rule) => void;
}

function withDefault(rows: EnumScore[], defaultScore = 0): EnumScore[] {
  const explicit = rows.filter((r) => !isEnumScoreDefault(r.value));
  const existing = rows.find((r) => isEnumScoreDefault(r.value));
  return [...explicit, { value: ENUM_SCORE_DEFAULT, score: existing?.score ?? defaultScore }];
}

/**
 * BR-004：邮箱域名 → 得分表。末行「其他」为未匹配域名的默认分。
 */
export default function DomainScoreRuleEditor({ rule, onChange }: Props) {
  const rows = withDefault(rule.enumScores ?? []);
  const explicitRows = rows.filter((r) => !isEnumScoreDefault(r.value));
  const defaultRow = rows.find((r) => isEnumScoreDefault(r.value))!;
  const [draftDomain, setDraftDomain] = useState('');
  const [draftScore, setDraftScore] = useState(0);

  useEffect(() => {
    const hasDefault = (rule.enumScores ?? []).some((e) => isEnumScoreDefault(e.value));
    if (!hasDefault) {
      onChange({ ...rule, enumScores: withDefault(rule.enumScores ?? [], 0) });
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [rule.id]);

  const normalizeDomain = (raw: string) =>
    raw.trim().toLowerCase().replace(/^@+/, '').replace(/^https?:\/\//, '');

  const commit = (nextExplicit: EnumScore[], defScore: number) => {
    onChange({
      ...rule,
      enumScores: [...nextExplicit, { value: ENUM_SCORE_DEFAULT, score: defScore }],
    });
  };

  const updateScore = (domain: string, score: number) => {
    if (isEnumScoreDefault(domain)) {
      commit(explicitRows, score);
      return;
    }
    commit(
      explicitRows.map((r) => (r.value === domain ? { ...r, score } : r)),
      defaultRow.score,
    );
  };

  const updateDomain = (from: string, toRaw: string) => {
    const to = normalizeDomain(toRaw);
    if (!to || isEnumScoreDefault(to)) return;
    if (explicitRows.some((r) => r.value !== from && r.value === to)) return;
    commit(
      explicitRows.map((r) => (r.value === from ? { ...r, value: to } : r)),
      defaultRow.score,
    );
  };

  const removeRow = (domain: string) => {
    if (isEnumScoreDefault(domain)) return;
    commit(
      explicitRows.filter((r) => r.value !== domain),
      defaultRow.score,
    );
  };

  const addRow = () => {
    const domain = normalizeDomain(draftDomain);
    if (!domain || isEnumScoreDefault(domain)) return;
    if (explicitRows.some((r) => r.value === domain)) {
      updateScore(domain, draftScore);
    } else {
      commit([...explicitRows, { value: domain, score: draftScore }], defaultRow.score);
    }
    setDraftDomain('');
    setDraftScore(0);
  };

  return (
    <div className="threshold-editor domain-score-editor">
      <p className="muted">
        按客户邮箱的<strong>域名</strong>（@ 之后）精确匹配得分。末行<strong>其他</strong>为未匹配域名的默认分。
      </p>

      <table className="enum-score-table domain-score-table">
        <thead>
          <tr>
            <th className="col-label">域名</th>
            <th className="col-score">得分</th>
            <th className="col-action">操作</th>
          </tr>
        </thead>
        <tbody>
          {explicitRows.map((entry) => (
            <tr key={entry.value}>
              <td className="col-label">
                <input
                  className="domain-input"
                  defaultValue={entry.value}
                  onBlur={(e) => {
                    if (e.target.value.trim() !== entry.value) {
                      updateDomain(entry.value, e.target.value);
                    }
                  }}
                  placeholder="gmail.com"
                  aria-label="域名"
                />
              </td>
              <td className="col-score">
                <input
                  type="number"
                  className="score-input"
                  value={entry.score}
                  aria-label={`${entry.value} 得分`}
                  onChange={(e) => updateScore(entry.value, Number(e.target.value))}
                />
              </td>
              <td className="col-action">
                <button type="button" className="btn-secondary" onClick={() => removeRow(entry.value)}>
                  删除
                </button>
              </td>
            </tr>
          ))}
          <tr className="row-default">
            <td className="col-label">
              其他 <span className="muted">（未匹配默认）</span>
            </td>
            <td className="col-score">
              <input
                type="number"
                className="score-input"
                value={defaultRow.score}
                aria-label="其他默认得分"
                onChange={(e) => updateScore(ENUM_SCORE_DEFAULT, Number(e.target.value))}
              />
            </td>
            <td className="col-action">
              <span className="status-ok">默认</span>
            </td>
          </tr>
        </tbody>
      </table>

      <div className="enum-score-add-row">
        <input
          className="domain-input"
          placeholder="新增域名，如 microsoft.com"
          value={draftDomain}
          onChange={(e) => setDraftDomain(e.target.value)}
        />
        <input
          type="number"
          className="score-input"
          value={draftScore}
          onChange={(e) => setDraftScore(Number(e.target.value))}
          aria-label="新域名得分"
        />
        <button type="button" onClick={addRow} disabled={!normalizeDomain(draftDomain)}>
          添加域名
        </button>
      </div>
    </div>
  );
}
