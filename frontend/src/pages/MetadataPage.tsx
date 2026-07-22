import { useCallback, useEffect, useState } from 'react';
import { api } from '../api/client';
import type { Branch, City, FieldSchema, RiskLevelConfig, ScoreMapping } from '../types';
import { formatMoney } from '../constants/labels';

type Tab = 'cities' | 'branches' | 'occupations' | 'scoreMap' | 'riskLevels';

const tabs: { id: Tab; label: string }[] = [
  { id: 'cities', label: '城市编码' },
  { id: 'branches', label: '支行' },
  { id: 'occupations', label: '职业列表' },
  { id: 'scoreMap', label: '分→等级' },
  { id: 'riskLevels', label: '等级→额度' },
];

export default function MetadataPage() {
  const [tab, setTab] = useState<Tab>('cities');
  const [message, setMessage] = useState('');
  const [q, setQ] = useState('');
  const [cities, setCities] = useState<City[]>([]);
  const [branches, setBranches] = useState<Branch[]>([]);
  const [occupation, setOccupation] = useState<FieldSchema | null>(null);
  const [scoreMaps, setScoreMaps] = useState<ScoreMapping[]>([]);
  const [riskLevels, setRiskLevels] = useState<RiskLevelConfig[]>([]);
  const [scoreType, setScoreType] = useState<'RETAIL' | 'PRIVATE'>('RETAIL');

  const load = useCallback(async () => {
    setMessage('');
    try {
      if (tab === 'cities') setCities(await api.listCities(q || undefined));
      if (tab === 'branches') setBranches(await api.listBranches(q || undefined));
      if (tab === 'occupations') setOccupation(await api.getOccupations());
      if (tab === 'scoreMap') setScoreMaps(await api.listScoreMappings());
      if (tab === 'riskLevels') setRiskLevels(await api.listMetadataRiskLevels());
    } catch (err) {
      setMessage(err instanceof Error ? err.message : '加载失败');
    }
  }, [tab, q]);

  useEffect(() => {
    load();
  }, [load]);

  const activeScoreMap = scoreMaps.find((m) => m.customerType === scoreType);

  const saveOccupationItem = async (code: string, label: string) => {
    if (!occupation) return;
    const items = [...(occupation.enumItems ?? [])];
    const idx = items.findIndex((i) => i.code === code);
    if (idx >= 0) items[idx] = { ...items[idx], labelChinese: label };
    else items.push({ code, labelChinese: label, enabled: true });
    const next = {
      ...occupation,
      enumItems: items,
      enumValues: items.map((i) => i.code),
    };
    setOccupation(await api.saveOccupations(next));
    setMessage('职业列表已保存');
  };

  const updateBandScore = async (index: number, field: 'minScore' | 'maxScore' | 'riskLevel', value: string) => {
    if (!activeScoreMap) return;
    const mappings = activeScoreMap.mappings.map((b, i) => {
      if (i !== index) return b;
      if (field === 'riskLevel') return { ...b, riskLevel: value };
      return { ...b, [field]: Number(value) };
    });
    const saved = await api.saveScoreMapping(activeScoreMap.id, {
      ...activeScoreMap,
      mappings,
    });
    setScoreMaps((prev) => prev.map((m) => (m.id === saved.id ? saved : m)));
    setMessage('分→等级已保存');
  };

  const saveRiskLevel = async (cfg: RiskLevelConfig) => {
    const saved = await api.saveRiskLevel(cfg.riskLevel, cfg);
    setRiskLevels((prev) => prev.map((r) => (r.riskLevel === saved.riskLevel ? saved : r)));
    setMessage('等级额度已保存');
  };

  return (
    <div className="metadata-page">
      <div className="page-header">
        <h2>元数据中心</h2>
      </div>
      <p className="muted page-intro">
        维护城市码表（身份证前四位）、支行、职业、默认分→等级（按零售/私行）、等级→转账额度。
      </p>
      <div className="filter-tabs">
        {tabs.map((t) => (
          <button
            key={t.id}
            type="button"
            className={`filter-tab ${tab === t.id ? 'active' : ''}`}
            onClick={() => setTab(t.id)}
          >
            {t.label}
          </button>
        ))}
      </div>
      {message && <div className="info-banner">{message}</div>}

      {(tab === 'cities' || tab === 'branches') && (
        <div className="actions" style={{ marginBottom: 12 }}>
          <input
            placeholder="搜索…"
            value={q}
            onChange={(e) => setQ(e.target.value)}
            style={{ maxWidth: 240 }}
          />
          <button type="button" className="btn-secondary" onClick={load}>
            查询
          </button>
        </div>
      )}

      {tab === 'cities' && (
        <div className="panel">
          <table>
            <thead>
              <tr>
                <th>城市码(前四位)</th>
                <th>城市</th>
                <th>省</th>
              </tr>
            </thead>
            <tbody>
              {cities.map((c) => (
                <tr key={c.cityCode}>
                  <td>
                    <code>{c.cityCode}</code>
                  </td>
                  <td>{c.cityName}</td>
                  <td>
                    {c.provinceName} ({c.provinceCode})
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {tab === 'branches' && (
        <div className="panel">
          <table>
            <thead>
              <tr>
                <th>mscode</th>
                <th>名称</th>
                <th>城市码</th>
                <th>地址</th>
                <th>营业时间</th>
              </tr>
            </thead>
            <tbody>
              {branches.map((b) => (
                <tr key={b.mscode}>
                  <td>
                    <code>{b.mscode}</code>
                  </td>
                  <td>{b.branchName}</td>
                  <td>{b.cityCode}</td>
                  <td>{b.address}</td>
                  <td>{b.businessHours}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <BranchEditor onSaved={async (b) => {
            await api.saveBranch(b.mscode, b);
            setMessage('支行已保存');
            await load();
          }} />
        </div>
      )}

      {tab === 'occupations' && occupation && (
        <div className="panel">
          <table>
            <thead>
              <tr>
                <th>编码</th>
                <th>中文名</th>
                <th>启用</th>
              </tr>
            </thead>
            <tbody>
              {(occupation.enumItems ?? []).map((item) => (
                <tr key={item.code}>
                  <td>
                    <code>{item.code}</code>
                  </td>
                  <td>
                    <input
                      defaultValue={item.labelChinese}
                      onBlur={(e) => {
                        if (e.target.value !== item.labelChinese) {
                          void saveOccupationItem(item.code, e.target.value);
                        }
                      }}
                    />
                  </td>
                  <td>{item.enabled ? '是' : '否'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {tab === 'scoreMap' && (
        <div className="panel">
          <div className="filter-tabs">
            {(['RETAIL', 'PRIVATE'] as const).map((t) => (
              <button
                key={t}
                type="button"
                className={`filter-tab ${scoreType === t ? 'active' : ''}`}
                onClick={() => setScoreType(t)}
              >
                {t === 'RETAIL' ? '零售' : '私行'}
              </button>
            ))}
          </div>
          {activeScoreMap ? (
            <table>
              <thead>
                <tr>
                  <th>最低分</th>
                  <th>最高分</th>
                  <th>等级编码</th>
                  <th>额度(映射内)</th>
                </tr>
              </thead>
              <tbody>
                {activeScoreMap.mappings.map((band, i) => (
                  <tr key={`${band.minScore}-${band.maxScore}`}>
                    <td>
                      <input
                        type="number"
                        defaultValue={band.minScore}
                        onBlur={(e) => void updateBandScore(i, 'minScore', e.target.value)}
                      />
                    </td>
                    <td>
                      <input
                        type="number"
                        defaultValue={band.maxScore}
                        onBlur={(e) => void updateBandScore(i, 'maxScore', e.target.value)}
                      />
                    </td>
                    <td>
                      <input
                        defaultValue={band.riskLevel}
                        onBlur={(e) => void updateBandScore(i, 'riskLevel', e.target.value)}
                      />
                    </td>
                    <td>{formatMoney(Number(band.transferLimit))}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          ) : (
            <p className="muted">无该客户类型映射</p>
          )}
        </div>
      )}

      {tab === 'riskLevels' && (
        <div className="panel">
          <table>
            <thead>
              <tr>
                <th>编码</th>
                <th>名称</th>
                <th>日非柜面</th>
                <th>单笔</th>
                <th>日转账</th>
                <th>锁定</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              {riskLevels.map((cfg) => (
                <RiskLevelRow key={cfg.riskLevel} cfg={cfg} onSave={saveRiskLevel} />
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}

function BranchEditor({ onSaved }: { onSaved: (b: Branch) => Promise<void> }) {
  const [form, setForm] = useState<Branch>({
    mscode: '',
    branchName: '',
    cityCode: '',
    address: '',
    businessHours: '周一至周五 9:00-17:00',
  });
  return (
    <div style={{ marginTop: 16, display: 'grid', gap: 8, maxWidth: 480 }}>
      <strong>新增/更新支行</strong>
      {(['mscode', 'branchName', 'cityCode', 'address', 'businessHours'] as const).map((k) => (
        <input
          key={k}
          placeholder={k}
          value={form[k]}
          onChange={(e) => setForm({ ...form, [k]: e.target.value })}
        />
      ))}
      <button type="button" onClick={() => void onSaved(form)} disabled={!form.mscode}>
        保存支行
      </button>
    </div>
  );
}

function RiskLevelRow({
  cfg,
  onSave,
}: {
  cfg: RiskLevelConfig;
  onSave: (c: RiskLevelConfig) => Promise<void>;
}) {
  const [draft, setDraft] = useState(cfg);
  useEffect(() => setDraft(cfg), [cfg]);
  return (
    <tr className={cfg.regulatoryLocked ? 'row-locked' : ''}>
      <td>
        <code>{cfg.riskLevel}</code>
      </td>
      <td>
        <input
          value={draft.displayName}
          disabled={cfg.regulatoryLocked}
          onChange={(e) => setDraft({ ...draft, displayName: e.target.value })}
        />
      </td>
      <td>
        <input
          type="number"
          value={draft.dailyNonCounterLimit}
          disabled={cfg.regulatoryLocked}
          onChange={(e) =>
            setDraft({ ...draft, dailyNonCounterLimit: Number(e.target.value) })
          }
        />
      </td>
      <td>
        <input
          type="number"
          value={draft.singleTransactionLimit}
          disabled={cfg.regulatoryLocked}
          onChange={(e) =>
            setDraft({ ...draft, singleTransactionLimit: Number(e.target.value) })
          }
        />
      </td>
      <td>
        <input
          type="number"
          value={draft.dailyTransferLimit}
          disabled={cfg.regulatoryLocked}
          onChange={(e) =>
            setDraft({ ...draft, dailyTransferLimit: Number(e.target.value) })
          }
        />
      </td>
      <td>{cfg.regulatoryLocked ? '是' : '否'}</td>
      <td>
        {!cfg.regulatoryLocked && (
          <button type="button" className="btn-secondary" onClick={() => void onSave(draft)}>
            保存
          </button>
        )}
      </td>
    </tr>
  );
}
