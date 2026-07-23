import { useEffect, useState, type FormEvent } from 'react';
import { api } from '../api/client';
import CustomerFactsForm from '../components/forms/CustomerFactsForm';
import RatingResultPanel from '../components/rating/RatingResultPanel';
import { customerTypeLabels, ratingCustomerTypes } from '../constants/labels';
import type { FieldSchema, RatingResponse, RiskLevelConfig, Rule } from '../types';
import { deriveAgeFacts } from '../utils/ageFromBirth';

function withDerivedAge(facts: Record<string, unknown>): Record<string, unknown> {
  return { ...facts, ...deriveAgeFacts(facts) };
}

const defaultFacts: Record<string, unknown> = withDerivedAge({
  gender: 'MALE',
  dateOfBirth: '1990-01-01',
  idCardNumber: '310101199001011234',
  accountOpenCity: '3101',
  email: 'user@gmail.com',
  annualIncome: 800000,
  jobTitle: 'GENERAL_MANAGER',
  companySize: 'LARGE',
  regionCode: 'SH',
  accountAgeYears: 5,
  kycLevel: 'ENHANCED',
  isRegulatoryBlacklist: false,
  isSanctionList: false,
  isJudicialFreeze: false,
  isPep: false,
  isSeriousViolation: false,
  LOCAL_REGULATION_CHECK: '未涉及',
  nationalityRisk: 'LOW',
  blacklistRegions: [],
  industryCode: 'IT',
  creditOverdueCount: 0,
  monthlyNonCounterTxCount: 22,
  isSalaryAccount: true,
  kycExpiredDays: 0,
  hasAbnormalTransaction: false,
});

const samplePresets: { label: string; type: string; facts: Record<string, unknown> }[] = [
  { label: '优质零售客户', type: 'RETAIL', facts: defaultFacts },
  {
    label: '监管黑名单',
    type: 'RETAIL',
    facts: { ...defaultFacts, isRegulatoryBlacklist: true, blacklistRegions: ['SH_REGULATORY'] },
  },
  {
    label: '地方监管涉及',
    type: 'RETAIL',
    facts: { ...defaultFacts, LOCAL_REGULATION_CHECK: '涉及' },
  },
  {
    label: '未成年人',
    type: 'RETAIL',
    facts: {
      ...defaultFacts,
      dateOfBirth: '2010-01-01',
      idCardNumber: '310101201001011234',
      jobTitle: 'STUDENT',
      annualIncome: 0,
    },
  },
  {
    label: '私行高净值',
    type: 'PRIVATE',
    facts: { ...defaultFacts, privateAum: 8000, annualIncome: 2000000 },
  },
  {
    label: '高风险行业',
    type: 'RETAIL',
    facts: {
      ...defaultFacts,
      industryCode: 'GAMBLING_CRYPTO',
      creditOverdueCount: 2,
      hasAbnormalTransaction: true,
      isSalaryAccount: false,
    },
  },
  {
    label: '收入职业不匹配',
    type: 'RETAIL',
    facts: {
      ...defaultFacts,
      dateOfBirth: '2006-01-01',
      idCardNumber: '310101200601011234',
      jobTitle: 'STUDENT',
      annualIncome: 800000,
      industryCode: 'OTHER',
      isSalaryAccount: false,
    },
  },
];

export default function PreviewPage() {
  const [customerType, setCustomerType] = useState('RETAIL');
  const [customerId, setCustomerId] = useState('C10086');
  const [facts, setFacts] = useState<Record<string, unknown>>(defaultFacts);
  const [schemas, setSchemas] = useState<FieldSchema[]>([]);
  const [rules, setRules] = useState<Rule[]>([]);
  const [riskLevels, setRiskLevels] = useState<RiskLevelConfig[]>([]);
  const [result, setResult] = useState<RatingResponse | null>(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    Promise.all([
      api.fieldSchemas(),
      api.riskLevelConfigs(),
      api.effectiveRules('RETAIL'),
      api.effectiveRules('BASE'),
      api.effectiveRules('PRIVATE'),
    ])
      .then(([schemaData, riskData, retailRules, baseRules, privateRules]) => {
        setSchemas(schemaData);
        setRiskLevels(riskData);
        const merged = new Map<string, Rule>();
        [...baseRules.rules, ...retailRules.rules, ...privateRules.rules].forEach((rule) => {
          merged.set(rule.id, rule);
        });
        setRules([...merged.values()]);
      })
      .catch(() => {});
  }, []);

  const runRating = async (persist: boolean) => {
    setLoading(true);
    setError('');
    if (!persist) setResult(null);
    try {
      const body = {
        requestId: `${persist ? 'eval' : 'preview'}-${Date.now()}`,
        customerId,
        customerType,
        facts,
      };
      const response = persist ? await api.evaluateRating(body) : await api.previewRating(body);
      setResult(response);
    } catch (err) {
      setError(err instanceof Error ? err.message : persist ? '正式评级失败' : '试算失败');
    } finally {
      setLoading(false);
    }
  };

  const loadPreset = (preset: (typeof samplePresets)[0]) => {
    setCustomerType(preset.type);
    setFacts(withDerivedAge({ ...preset.facts }));
    setResult(null);
  };

  return (
    <div className="preview-page">
      <div className="page-header">
        <h2>客户试算预览</h2>
      </div>
      <p className="muted page-intro">
        填写客户信息后进行试算，系统将展示风险等级、转账额度及每条规则的得分明细。无需了解 JSON 或技术字段。
      </p>

      <form
        className="panel preview-form"
        onSubmit={(e: FormEvent) => {
          e.preventDefault();
          runRating(false);
        }}
      >
        <div className="form-row">
          <label>
            客户类型
            <select value={customerType} onChange={(e) => setCustomerType(e.target.value)}>
              {ratingCustomerTypes.map((k) => (
                <option key={k} value={k}>
                  {customerTypeLabels[k]}
                </option>
              ))}
            </select>
          </label>
          <label>
            客户编号
            <input
              value={customerId}
              onChange={(e) => setCustomerId(e.target.value)}
              placeholder="例如 C10086"
            />
          </label>
        </div>

        <div className="sample-buttons">
          <span className="muted">快速载入样例：</span>
          {samplePresets.map((p) => (
            <button key={p.label} type="button" className="btn-secondary" onClick={() => loadPreset(p)}>
              {p.label}
            </button>
          ))}
        </div>

        {schemas.length > 0 && (
          <CustomerFactsForm
            schemas={schemas}
            facts={facts}
            customerType={customerType}
            onChange={setFacts}
          />
        )}

        <div className="actions">
          <button type="submit" disabled={loading}>
            {loading ? '试算中...' : '开始试算'}
          </button>
          <button
            type="button"
            className="btn-secondary"
            disabled={loading}
            onClick={() => runRating(true)}
          >
            正式评级并保存
          </button>
        </div>
      </form>

      {error && <div className="error-banner">{error}</div>}

      {result && (
        <RatingResultPanel result={result} rules={rules} riskLevels={riskLevels} />
      )}
    </div>
  );
}
