import { formatSegmentRange, formatMoney, labelEnum, ruleTypeLabels } from '../../constants/labels';
import RuleNameWithKey from '../rules/RuleNameWithKey';
import type { RatingResponse, RiskLevelConfig, Rule } from '../../types';

interface Props {
  result: RatingResponse;
  rules: Rule[];
  riskLevels: RiskLevelConfig[];
}

export default function RatingResultPanel({ result, rules, riskLevels }: Props) {
  const ruleMap = new Map(rules.map((rule) => [rule.id, rule]));
  const levelConfig = riskLevels.find((r) => r.riskLevel === result.riskLevel);

  return (
    <div className="panel result-panel">
      <h3>评级结果</h3>
      <div className="result-summary">
        <div className={`result-card ${result.forcedByBlacklist ? 'danger' : ''}`}>
          <span className="result-label">风险等级</span>
          <strong className="result-value">
            {levelConfig?.displayName ?? result.riskLevel}
          </strong>
          {result.forcedByBlacklist && <span className="badge badge-force">强制定级</span>}
        </div>
        <div className="result-card">
          <span className="result-label">综合得分</span>
          <strong className="result-value">{result.totalScore} 分</strong>
        </div>
        <div className="result-card">
          <span className="result-label">日非柜面转账上限</span>
          <strong className="result-value">{formatMoney(result.transferLimit)}</strong>
        </div>
        {levelConfig && (
          <div className="result-card">
            <span className="result-label">单笔非柜面上限</span>
            <strong className="result-value">{formatMoney(levelConfig.singleTransactionLimit)}</strong>
          </div>
        )}
      </div>

      <h4>规则命中明细</h4>
      <table>
        <thead>
          <tr>
            <th>规则名称</th>
            <th>类型</th>
            <th>是否命中</th>
            <th>得分</th>
            <th>说明</th>
          </tr>
        </thead>
        <tbody>
          {result.ruleHits.map((hit) => (
            <tr key={hit.ruleId} className={hit.matched ? 'row-hit' : 'row-miss'}>
              <td>
                <RuleNameWithKey
                  name={hit.ruleName}
                  ruleKey={hit.ruleId}
                  rule={ruleMap.get(hit.ruleId)}
                  variant="compact"
                />
              </td>
              <td>{ruleTypeLabels[hit.ruleType] ?? hit.ruleType}</td>
              <td>
                <span className={hit.matched ? 'tag tag-yes' : 'tag tag-no'}>
                  {hit.matched ? '命中' : '未命中'}
                </span>
              </td>
              <td>{hit.matched ? `${hit.score} 分` : '—'}</td>
              <td>{hit.description}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export { formatSegmentRange, labelEnum };
