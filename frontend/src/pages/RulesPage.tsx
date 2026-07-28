import { useCallback, useEffect, useState } from 'react';
import { api } from '../api/client';
import RuleDetailPanel from '../components/rules/RuleDetailPanel';
import RuleHistoryPanel from '../components/rules/RuleHistoryPanel';
import ValidationSummary from '../components/ValidationSummary';
import { ruleEffectClassLabels, ruleTypeLabels } from '../constants/labels';
import type { FieldSchema, Rule, ValidationIssue } from '../types';
import { extractRuleFieldKeys, formatRuleKeyWithFields } from '../utils/ruleFields';
import { buildNewCompositeScoreRule } from '../utils/compositeScoreForm';
import { isForceLevelRule, ruleEffectClass, type RuleEffectClass } from '../utils/ruleEffectClass';
import { normalizeRule } from '../utils/segment';
import { validateRulesLocally } from '../validation/ruleValidation';

/** BR-009：统一规则集（BASE），不再按零售/私行分轨编辑规则 */
const UNIFIED_RULE_TYPE = 'BASE';

export default function RulesPage() {
  const customerType = UNIFIED_RULE_TYPE;
  const [rules, setRules] = useState<Rule[]>([]);
  const [schemas, setSchemas] = useState<FieldSchema[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [issues, setIssues] = useState<ValidationIssue[]>([]);
  const [message, setMessage] = useState('');
  const [loading, setLoading] = useState(true);
  const [filter, setFilter] = useState<'ALL' | RuleEffectClass>('ALL');
  const [editorTab, setEditorTab] = useState<'edit' | 'history'>('edit');
  const [historyRefreshKey, setHistoryRefreshKey] = useState(0);
  const [ruleSetId, setRuleSetId] = useState<string>('');

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [schemaData, effective] = await Promise.all([
        api.fieldSchemas(),
        api.effectiveRules(customerType),
      ]);
      setSchemas(schemaData);
      setRules(effective.rules.map(normalizeRule));
      setRuleSetId(effective.ruleSet.id);
      setSelectedId((prev) =>
        prev && effective.rules.some((r) => r.id === prev)
          ? prev
          : (effective.rules[0]?.id ?? null),
      );
      setIssues([]);
    } catch (err) {
      setMessage(err instanceof Error ? err.message : '加载失败');
    } finally {
      setLoading(false);
    }
  }, [customerType]);

  useEffect(() => {
    load();
  }, [load]);

  useEffect(() => {
    setEditorTab('edit');
  }, [selectedId]);

  const selectedRule = rules.find((r) => r.id === selectedId);
  const forceLevelSelected = selectedRule ? isForceLevelRule(selectedRule) : false;

  const filteredRules = rules.filter((r) => {
    if (filter === 'ALL') return true;
    return ruleEffectClass(r.ruleType) === filter;
  });

  const runValidation = async (currentRules: Rule[]) => {
    const local = validateRulesLocally(currentRules, schemas);
    setIssues(local.issues);
    if (!local.valid) return false;
    try {
      const server = await api.validateRules(customerType, currentRules);
      setIssues(server.issues);
      return server.valid;
    } catch (err) {
      setMessage(err instanceof Error ? err.message : '服务端校验失败');
      return false;
    }
  };

  const saveRule = async () => {
    if (!selectedRule) return;
    const valid = await runValidation(rules);
    if (!valid) {
      setMessage('请先修正校验错误后再保存');
      return;
    }
    try {
      await api.updateRule(selectedRule.id, selectedRule);
      setMessage('已提交复核（待 Checker 批准后生效）');
      setHistoryRefreshKey((key) => key + 1);
      setEditorTab('history');
      await load();
    } catch (err) {
      setMessage(err instanceof Error ? err.message : '保存失败');
    }
  };

  const createCompositeRule = async () => {
    if (!ruleSetId) {
      setMessage('规则集未加载，无法新建');
      return;
    }
    try {
      const draft = buildNewCompositeScoreRule(ruleSetId);
      const created = await api.createRule(draft);
      setMessage('已新建组合条件得分规则（可继续编辑后提交复核）');
      await load();
      setSelectedId(created.id);
      setEditorTab('edit');
    } catch (err) {
      setMessage(err instanceof Error ? err.message : '新建失败');
    }
  };

  const updateSelected = (updated: Rule) => {
    const normalized = normalizeRule(updated);
    setRules((prev) => prev.map((r) => (r.id === normalized.id ? normalized : r)));
    setIssues(
      validateRulesLocally(
        rules.map((r) => (r.id === normalized.id ? normalized : r)),
        schemas,
      ).issues,
    );
  };

  if (loading) {
    return <div className="panel">加载中...</div>;
  }

  return (
    <div className="rules-page">
      <div className="page-header">
        <h2>评分规则（统一规则集）</h2>
        <div className="actions">
          <button type="button" className="btn-secondary" onClick={createCompositeRule}>
            新建组合条件
          </button>
          <button type="button" className="btn-secondary" onClick={() => runValidation(rules)}>
            校验规则
          </button>
          <button type="button" onClick={saveRule} disabled={!selectedRule}>
            提交复核
          </button>
        </div>
      </div>

      {message && <div className="info-banner">{message}</div>}
      <ValidationSummary issues={issues} />

      <div className="filter-tabs">
        {(['ALL', 'FORCE_LEVEL', 'SCORE'] as const).map((f) => (
          <button
            key={f}
            type="button"
            className={`filter-tab ${filter === f ? 'active' : ''}`}
            onClick={() => setFilter(f)}
          >
            {f === 'ALL' ? '全部' : ruleEffectClassLabels[f]}
          </button>
        ))}
      </div>

      <div className="rules-layout">
        <aside className="rule-list">
          {filteredRules.map((rule) => (
            <button
              key={rule.id}
              type="button"
              className={`rule-item ${rule.id === selectedId ? 'active' : ''} ${
                isForceLevelRule(rule) ? 'force-level' : ''
              }`}
              onClick={() => setSelectedId(rule.id)}
            >
              <strong>{rule.name}</strong>
              <span className="rule-item-meta">
                {ruleEffectClassLabels[ruleEffectClass(rule.ruleType)]}
                {' · '}
                {ruleTypeLabels[rule.ruleType] ?? rule.ruleType}
              </span>
            </button>
          ))}
        </aside>

        <section className="rule-editor panel">
          {selectedRule ? (
            <>
              {forceLevelSelected && (
                <div className="regulatory-banner">
                  强制定级：命中后直接给出等级，可短路后续计分；变更须经 Maker-Checker 批准后生效
                  {selectedRule.regulationRef && (
                    <div className="muted">依据说明：{selectedRule.regulationRef}</div>
                  )}
                </div>
              )}
              {selectedRule.description && (
                <p className="rule-desc">{selectedRule.description}</p>
              )}

              <div className="editor-tabs">
                <button
                  type="button"
                  className={`filter-tab ${editorTab === 'edit' ? 'active' : ''}`}
                  onClick={() => setEditorTab('edit')}
                >
                  规则编辑
                </button>
                <button
                  type="button"
                  className={`filter-tab ${editorTab === 'history' ? 'active' : ''}`}
                  onClick={() => setEditorTab('history')}
                >
                  修改历史
                </button>
              </div>

              {editorTab === 'edit' ? (
                <>
                  <div className="form-row">
                    <label>
                      <span className="rule-key">
                        {formatRuleKeyWithFields(
                          selectedRule.id,
                          extractRuleFieldKeys(selectedRule),
                        )}
                      </span>
                      <span className="field-label">规则名称</span>
                      <input
                        value={selectedRule.name}
                        onChange={(e) =>
                          updateSelected({ ...selectedRule, name: e.target.value })
                        }
                      />
                    </label>
                    <label className="checkbox field-inline">
                      <input
                        type="checkbox"
                        checked={selectedRule.enabled}
                        onChange={(e) =>
                          updateSelected({ ...selectedRule, enabled: e.target.checked })
                        }
                      />
                      启用此规则
                    </label>
                  </div>

                  <RuleDetailPanel
                    rule={selectedRule}
                    schemas={schemas}
                    readOnly={
                      ![
                        'THRESHOLD_RULE',
                        'ENUM_SCORE_RULE',
                        'SCORE_RULE',
                        'COMPOSITE_SCORE_RULE',
                        'BLACKLIST_RULE',
                        'OVERRIDE_RULE',
                      ].includes(selectedRule.ruleType)
                    }
                    onChange={updateSelected}
                  />
                </>
              ) : (
                <RuleHistoryPanel ruleId={selectedRule.id} refreshKey={historyRefreshKey} />
              )}
            </>
          ) : (
            <p className="muted">请从左侧选择一条规则</p>
          )}
        </section>
      </div>
    </div>
  );
}
