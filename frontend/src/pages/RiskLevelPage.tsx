import { useEffect, useState } from 'react';
import { api } from '../api/client';
import { formatMoney } from '../constants/labels';
import type { RiskLevelConfig } from '../types';

export default function RiskLevelPage() {
  const [configs, setConfigs] = useState<RiskLevelConfig[]>([]);
  const [error, setError] = useState('');

  useEffect(() => {
    api
      .riskLevelConfigs()
      .then(setConfigs)
      .catch((err) => setError(err instanceof Error ? err.message : '加载失败'));
  }, []);

  return (
    <div className="risk-level-page">
      <div className="page-header">
        <h2>风险等级与非柜面转账额度</h2>
      </div>
      <p className="muted page-intro">
        下表为各风险等级对应的非柜面（网银、手机银行等）转账上限。标记为「监管锁定」的参数由合规部门统一维护。
      </p>
      {error && <div className="error-banner">{error}</div>}
      <div className="panel">
        <table>
          <thead>
            <tr>
              <th>风险等级</th>
              <th>日累计非柜面上限</th>
              <th>单笔非柜面上限</th>
              <th>适用说明</th>
              <th>监管锁定</th>
            </tr>
          </thead>
          <tbody>
            {configs.map((cfg) => (
              <tr key={cfg.riskLevel} className={cfg.regulatoryLocked ? 'row-locked' : ''}>
                <td>
                  <strong>{cfg.displayName}</strong>
                </td>
                <td>{formatMoney(cfg.dailyNonCounterLimit)}</td>
                <td>{formatMoney(cfg.singleTransactionLimit)}</td>
                <td>{cfg.description}</td>
                <td>{cfg.regulatoryLocked ? '是' : '否'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
