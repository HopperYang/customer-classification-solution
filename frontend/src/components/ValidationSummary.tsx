import type { ValidationIssue } from '../types';

interface Props {
  issues: ValidationIssue[];
}

export default function ValidationSummary({ issues }: Props) {
  if (issues.length === 0) {
    return null;
  }

  return (
    <div className="validation-summary">
      <h3>校验结果</h3>
      <ul>
        {issues.map((issue, index) => (
          <li key={`${issue.path}-${index}`} className={`issue-${issue.severity}`}>
            <strong>{issue.path}</strong>: {issue.message}
            <span className="issue-code"> ({issue.code})</span>
          </li>
        ))}
      </ul>
    </div>
  );
}
