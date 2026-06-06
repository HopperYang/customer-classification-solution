import { useCallback, useEffect, useState } from 'react';
import { api } from '../../api/client';
import type { RuleChange, RuleRevisionCompare, RuleRevisionDetail, RuleRevisionSummary } from '../../types';

interface Props {
  ruleId: string;
  refreshKey?: number;
}

function formatTime(value: string): string {
  try {
    return new Date(value).toLocaleString('zh-CN');
  } catch {
    return value;
  }
}

function DiffTable({ changes }: { changes: RuleChange[] }) {
  if (changes.length === 0) {
    return <p className="muted">无差异</p>;
  }
  return (
    <table className="diff-table compact-table">
      <thead>
        <tr>
          <th>字段</th>
          <th>修改前</th>
          <th>修改后</th>
        </tr>
      </thead>
      <tbody>
        {changes.map((change) => (
          <tr key={change.field}>
            <td>{change.label}</td>
            <td>
              <pre className="diff-value">{change.oldValue}</pre>
            </td>
            <td>
              <pre className="diff-value changed">{change.newValue}</pre>
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

export default function RuleHistoryPanel({ ruleId, refreshKey = 0 }: Props) {
  const [revisions, setRevisions] = useState<RuleRevisionSummary[]>([]);
  const [selectedRevision, setSelectedRevision] = useState<RuleRevisionDetail | null>(null);
  const [compareFrom, setCompareFrom] = useState('');
  const [compareTo, setCompareTo] = useState('');
  const [compareResult, setCompareResult] = useState<RuleRevisionCompare | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadRevisions = useCallback(async () => {
    setLoading(true);
    setError('');
    setSelectedRevision(null);
    setCompareResult(null);
    try {
      const data = await api.getRuleRevisions(ruleId);
      setRevisions(data);
      if (data.length >= 2) {
        setCompareFrom(data[1].id);
        setCompareTo(data[0].id);
      } else if (data.length === 1) {
        setCompareFrom(data[0].id);
        setCompareTo(data[0].id);
      } else {
        setCompareFrom('');
        setCompareTo('');
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : '加载修改历史失败');
      setRevisions([]);
    } finally {
      setLoading(false);
    }
  }, [ruleId]);

  useEffect(() => {
    loadRevisions();
  }, [loadRevisions, refreshKey]);

  const viewRevision = async (revisionId: string) => {
    try {
      const detail = await api.getRuleRevision(revisionId);
      setSelectedRevision(detail);
      setCompareResult(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : '加载版本详情失败');
    }
  };

  const runCompare = async () => {
    if (!compareFrom || !compareTo) {
      setError('请选择两个版本进行对比');
      return;
    }
    if (compareFrom === compareTo) {
      setError('请选择不同的版本进行对比');
      return;
    }
    setError('');
    try {
      const result = await api.compareRuleRevisions(compareFrom, compareTo);
      setCompareResult(result);
      setSelectedRevision(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : '对比失败');
    }
  };

  if (loading) {
    return <p className="muted">加载修改历史中...</p>;
  }

  if (revisions.length === 0) {
    return <p className="muted">暂无修改记录。保存规则变更后将自动生成历史版本。</p>;
  }

  return (
    <div className="rule-history-panel">
      {error && <div className="error-banner">{error}</div>}

      <section className="rule-section">
        <h4>修改历史</h4>
        <table className="compact-table">
          <thead>
            <tr>
              <th>版本</th>
              <th>修改时间</th>
              <th>操作人</th>
              <th>摘要</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {revisions.map((rev) => (
              <tr key={rev.id} className={selectedRevision?.id === rev.id ? 'row-hit' : ''}>
                <td>v{rev.revisionNumber}</td>
                <td>{formatTime(rev.changedAt)}</td>
                <td>{rev.changedBy}</td>
                <td>{rev.summary ?? `${rev.changeCount} 项变更`}</td>
                <td>
                  <button type="button" className="btn-secondary btn-small" onClick={() => viewRevision(rev.id)}>
                    查看变更
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </section>

      {selectedRevision && (
        <section className="rule-section">
          <h4>
            版本 v{selectedRevision.revisionNumber} 变更明细
            <span className="muted history-meta">
              {formatTime(selectedRevision.changedAt)} · {selectedRevision.changedBy}
            </span>
          </h4>
          <DiffTable changes={selectedRevision.changes} />
        </section>
      )}

      {revisions.length >= 2 && (
        <section className="rule-section">
          <h4>版本对比</h4>
          <p className="muted">选择两个历史版本，对比该时间点的规则差异。</p>
          <div className="compare-controls form-row">
            <label>
              较早版本
              <select value={compareFrom} onChange={(e) => setCompareFrom(e.target.value)}>
                {revisions.map((rev) => (
                  <option key={rev.id} value={rev.id}>
                    v{rev.revisionNumber} · {formatTime(rev.changedAt)}
                  </option>
                ))}
              </select>
            </label>
            <label>
              较晚版本
              <select value={compareTo} onChange={(e) => setCompareTo(e.target.value)}>
                {revisions.map((rev) => (
                  <option key={rev.id} value={rev.id}>
                    v{rev.revisionNumber} · {formatTime(rev.changedAt)}
                  </option>
                ))}
              </select>
            </label>
            <button type="button" onClick={runCompare}>
              对比
            </button>
          </div>
          {compareResult && (
            <>
              <p className="muted">
                对比结果：v{compareResult.fromRevisionNumber} → v{compareResult.toRevisionNumber}
              </p>
              <DiffTable changes={compareResult.changes} />
            </>
          )}
        </section>
      )}
    </div>
  );
}
