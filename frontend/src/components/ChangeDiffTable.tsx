import type { RuleChange } from '../types';

function formatDiffValue(value: unknown): string {
  if (value == null || value === '') return '（空）';
  if (typeof value === 'string') return value;
  try {
    return JSON.stringify(value, null, 2);
  } catch {
    return String(value);
  }
}

interface Props {
  changes?: RuleChange[] | null;
  emptyText?: string;
}

/** 变更对比表：修改前 / 修改后高亮 */
export default function ChangeDiffTable({ changes, emptyText = '无字段级差异明细' }: Props) {
  if (!changes || changes.length === 0) {
    return <p className="muted">{emptyText}</p>;
  }
  return (
    <table className="diff-table compact-table approval-diff-table">
      <thead>
        <tr>
          <th>变更项</th>
          <th>修改前</th>
          <th>修改后</th>
        </tr>
      </thead>
      <tbody>
        {changes.map((change) => (
          <tr key={change.field || change.label}>
            <td className="diff-label">{change.label || change.field}</td>
            <td>
              <pre className="diff-value diff-old">{formatDiffValue(change.oldValue)}</pre>
            </td>
            <td>
              <pre className="diff-value diff-new">{formatDiffValue(change.newValue)}</pre>
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}
