import { useState } from 'react';
import type { EnumScore, Rule } from '../types';

interface Props {
  rule: Rule;
  onChange: (rule: Rule) => void;
}

/**
 * BR-004：邮箱域名 → 得分表。业务可增删域名行，仅改分即可。
 */
export default function DomainScoreRuleEditor({ rule, onChange }: Props) {
  const rows = rule.enumScores ?? [];
  const [draftDomain, setDraftDomain] = useState('');
  const [draftScore, setDraftScore] = useState(0);

  const normalizeDomain = (raw: string) =>
    raw.trim().toLowerCase().replace(/^@+/, '').replace(/^https?:\/\//, '');

  const updateScore = (domain: string, score: number) => {
    onChange({
      ...rule,
      enumScores: rows.map((r) => (r.value === domain ? { ...r, score } : r)),
    });
  };

  const updateDomain = (from: string, toRaw: string) => {
    const to = normalizeDomain(toRaw);
    if (!to) return;
    if (rows.some((r) => r.value !== from && r.value === to)) return;
    onChange({
      ...rule,
      enumScores: rows.map((r) => (r.value === from ? { ...r, value: to } : r)),
    });
  };

  const removeRow = (domain: string) => {
    onChange({
      ...rule,
      enumScores: rows.filter((r) => r.value !== domain),
    });
  };

  const addRow = () => {
    const domain = normalizeDomain(draftDomain);
    if (!domain) return;
    if (rows.some((r) => r.value === domain)) {
      updateScore(domain, draftScore);
    } else {
      const next: EnumScore[] = [...rows, { value: domain, score: draftScore }];
      onChange({ ...rule, enumScores: next });
    }
    setDraftDomain('');
    setDraftScore(0);
  };

  return (
    <div className="threshold-editor domain-score-editor">
      <p className="muted">
        按客户邮箱的<strong>域名</strong>（@ 之后）精确匹配得分。未配置的域名不计分。
        可直接增删域名行，或只改已有域名的得分。
      </p>
      <div className="segments">
        <div className="segments-header">
          <span>域名</span>
          <span>得分</span>
          <span />
        </div>
        {rows.map((entry) => (
          <div key={entry.value} className="segment-row segment-row-friendly">
            <input
              defaultValue={entry.value}
              onBlur={(e) => {
                if (e.target.value.trim() !== entry.value) {
                  updateDomain(entry.value, e.target.value);
                }
              }}
              placeholder="gmail.com"
            />
            <label>
              得分
              <input
                type="number"
                value={entry.score}
                onChange={(e) => updateScore(entry.value, Number(e.target.value))}
              />
            </label>
            <button type="button" className="btn-secondary" onClick={() => removeRow(entry.value)}>
              删除
            </button>
          </div>
        ))}
      </div>
      <div className="actions" style={{ marginTop: 12 }}>
        <input
          placeholder="新增域名，如 microsoft.com"
          value={draftDomain}
          onChange={(e) => setDraftDomain(e.target.value)}
          style={{ maxWidth: 240 }}
        />
        <input
          type="number"
          value={draftScore}
          onChange={(e) => setDraftScore(Number(e.target.value))}
          style={{ maxWidth: 96 }}
          aria-label="新域名得分"
        />
        <button type="button" onClick={addRow} disabled={!normalizeDomain(draftDomain)}>
          添加域名
        </button>
      </div>
    </div>
  );
}
