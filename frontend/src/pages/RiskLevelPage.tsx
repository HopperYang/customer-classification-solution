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
        <h2>风险等级与转账额度</h2>
      </div>
      <p className="muted page-intro">
        等级主数据来自 <code>grade-levels.json</code>（正式业务 JSON 替换后重启服务生效）。评分结果映射到等级编码后，按本表解析额度。
      </p>
      {error && <div className="error-banner">{error}</div>}
      <div className="panel">
        <table>
          <thead>
            <tr>
              <th>等级编码</th>
              <th>风险等级</th>
              <th>日累计非柜面上限</th>
              <th>单笔非柜面上限</th>
              <th>每日转账限额</th>
              <th>适用说明</th>
              <th>监管锁定</th>
            </tr>
          </thead>
          <tbody>
            {configs.map((cfg) => (
              <tr key={cfg.riskLevel} className={cfg.regulatoryLocked ? 'row-locked' : ''}>
                <td>
                  <code>{cfg.riskLevel}</code>
                </td>
                <td>
                  <strong>{cfg.displayName}</strong>
                  {cfg.displayNameEnglish ? (
                    <div className="muted">{cfg.displayNameEnglish}</div>
                  ) : null}
                </td>
                <td>{formatMoney(cfg.dailyNonCounterLimit)}</td>
                <td>{formatMoney(cfg.singleTransactionLimit)}</td>
                <td>{formatMoney(cfg.dailyTransferLimit ?? cfg.dailyNonCounterLimit)}</td>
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
