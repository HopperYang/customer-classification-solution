import { useCallback, useEffect, useMemo, useState } from 'react';
import { api } from '../api/client';
import { operatorLabels } from '../constants/labels';
import type { FieldSchema } from '../types';

const DATA_TYPES = ['NUMBER', 'ENUM', 'BOOLEAN', 'STRING'] as const;

const DATA_TYPE_LABELS: Record<string, string> = {
  NUMBER: '数字',
  ENUM: '枚举',
  BOOLEAN: '布尔',
  STRING: '文本',
};

const OPERATORS_BY_TYPE: Record<string, string[]> = {
  NUMBER: ['EQ', 'NE', 'GT', 'GTE', 'LT', 'LTE', 'BETWEEN'],
  ENUM: ['EQ', 'NE', 'IN', 'NOT_IN'],
  BOOLEAN: ['EQ'],
  STRING: ['EQ', 'NE', 'CONTAINS'],
};

const emptyForm = (): FieldSchema => ({
  fieldKey: '',
  displayName: '',
  dataType: 'NUMBER',
  operators: [...OPERATORS_BY_TYPE.NUMBER],
  enumValues: [],
  valueSource: '',
});

export default function FieldSchemasAdminPage() {
  const [schemas, setSchemas] = useState<FieldSchema[]>([]);
  const [selectedKey, setSelectedKey] = useState<string | null>(null);
  const [form, setForm] = useState<FieldSchema>(emptyForm());
  const [isNew, setIsNew] = useState(false);
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await api.adminFieldSchemas();
      setSchemas(data.sort((a, b) => a.fieldKey.localeCompare(b.fieldKey)));
    } catch (err) {
      setError(err instanceof Error ? err.message : '加载失败');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const availableOperators = useMemo(
    () => OPERATORS_BY_TYPE[form.dataType] ?? ['EQ'],
    [form.dataType],
  );

  const selectSchema = (schema: FieldSchema) => {
    setIsNew(false);
    setSelectedKey(schema.fieldKey);
    setForm({ ...schema, enumValues: schema.enumValues ?? [] });
    setMessage('');
    setError('');
  };

  const startCreate = () => {
    setIsNew(true);
    setSelectedKey(null);
    setForm(emptyForm());
    setMessage('');
    setError('');
  };

  const updateForm = (patch: Partial<FieldSchema>) => {
    setForm((prev) => {
      const next = { ...prev, ...patch };
      if (patch.dataType && patch.dataType !== prev.dataType) {
        next.operators = [...(OPERATORS_BY_TYPE[patch.dataType] ?? ['EQ'])];
        next.enumValues = patch.dataType === 'ENUM' ? prev.enumValues ?? [] : [];
      }
      return next;
    });
  };

  const toggleOperator = (op: string) => {
    setForm((prev) => {
      const has = prev.operators.includes(op);
      const nextOps = has ? prev.operators.filter((o) => o !== op) : [...prev.operators, op];
      return { ...prev, operators: nextOps.length > 0 ? nextOps : [op] };
    });
  };

  const validateLocally = (): string | null => {
    if (!form.fieldKey.trim()) return '字段 Key 不能为空';
    if (!/^[a-z][a-zA-Z0-9_]*$/.test(form.fieldKey)) {
      return '字段 Key 须以小写字母开头，仅含字母、数字、下划线';
    }
    if (!form.displayName.trim()) return '显示名称不能为空';
    if (form.operators.length === 0) return '至少选择一个运算符';
    if (form.dataType === 'ENUM' && (!form.enumValues || form.enumValues.length === 0)) {
      return 'ENUM 类型须配置至少一个枚举值';
    }
    return null;
  };

  const save = async () => {
    const validationError = validateLocally();
    if (validationError) {
      setError(validationError);
      return;
    }
    setSaving(true);
    setError('');
    setMessage('');
    try {
      const payload: FieldSchema = {
        ...form,
        enumValues: form.dataType === 'ENUM' ? form.enumValues : undefined,
      };
      if (isNew) {
        const created = await api.createFieldSchema(payload);
        setMessage('字段已创建');
        setIsNew(false);
        setSelectedKey(created.fieldKey);
        setForm({ ...created, enumValues: created.enumValues ?? [] });
      } else {
        await api.updateFieldSchema(form.fieldKey, payload);
        setMessage('字段已保存');
      }
      await load();
    } catch (err) {
      setError(err instanceof Error ? err.message : '保存失败');
    } finally {
      setSaving(false);
    }
  };

  if (loading) {
    return <div className="panel">加载中...</div>;
  }

  return (
    <div className="field-schemas-admin">
      <div className="page-header">
        <h2>字段元数据管理</h2>
        <div className="actions">
          <button type="button" className="btn-secondary" onClick={startCreate}>
            新增字段
          </button>
          <button type="button" onClick={save} disabled={saving || (!isNew && !selectedKey)}>
            {saving ? '保存中...' : isNew ? '创建字段' : '保存修改'}
          </button>
        </div>
      </div>

      <p className="muted page-intro">
        配置规则引擎可用的客户事实字段。新增字段将自动出现在试算表单的「扩展字段」区域；如需固定分组显示，可在
        `labels.ts` 的 fieldGroups 中配置。
      </p>

      {message && <div className="info-banner">{message}</div>}
      {error && <div className="error-banner">{error}</div>}

      <div className="rules-layout">
        <aside className="rule-list">
          {schemas.map((schema) => (
            <button
              key={schema.fieldKey}
              type="button"
              className={`rule-item ${schema.fieldKey === selectedKey && !isNew ? 'active' : ''}`}
              onClick={() => selectSchema(schema)}
            >
              <strong>{schema.displayName}</strong>
              <span className="rule-item-meta">
                {schema.fieldKey} · {DATA_TYPE_LABELS[schema.dataType] ?? schema.dataType}
              </span>
            </button>
          ))}
        </aside>

        <section className="rule-editor panel">
          {isNew || selectedKey ? (
            <>
              <div className="form-row">
                <label>
                  字段 Key（代码名）
                  <input
                    value={form.fieldKey}
                    disabled={!isNew}
                    placeholder="例如 monthlyIncome"
                    onChange={(e) => updateForm({ fieldKey: e.target.value.trim() })}
                  />
                </label>
                <label>
                  显示名称
                  <input
                    value={form.displayName}
                    onChange={(e) => updateForm({ displayName: e.target.value })}
                  />
                </label>
              </div>

              <div className="form-row">
                <label>
                  数据类型
                  <select
                    value={form.dataType}
                    onChange={(e) => updateForm({ dataType: e.target.value })}
                  >
                    {DATA_TYPES.map((type) => (
                      <option key={type} value={type}>
                        {DATA_TYPE_LABELS[type]} ({type})
                      </option>
                    ))}
                  </select>
                </label>
                <label>
                  取值来源
                  <input
                    value={form.valueSource ?? ''}
                    placeholder="例如 核心客户信息系统"
                    onChange={(e) => updateForm({ valueSource: e.target.value })}
                  />
                </label>
              </div>

              <section className="rule-section">
                <h4>可用运算符</h4>
                <div className="checkbox-group inline-checkboxes">
                  {availableOperators.map((op) => (
                    <label key={op} className="checkbox field-inline">
                      <input
                        type="checkbox"
                        checked={form.operators.includes(op)}
                        onChange={() => toggleOperator(op)}
                      />
                      {operatorLabels[op] ?? op}
                    </label>
                  ))}
                </div>
              </section>

              {form.dataType === 'ENUM' && (
                <section className="rule-section">
                  <h4>枚举取值</h4>
                  <p className="muted">每行一个代码值，例如 GENERAL_MANAGER</p>
                  <textarea
                    rows={6}
                    value={(form.enumValues ?? []).join('\n')}
                    onChange={(e) =>
                      updateForm({
                        enumValues: e.target.value
                          .split('\n')
                          .map((line) => line.trim())
                          .filter(Boolean),
                      })
                    }
                  />
                </section>
              )}

              <section className="rule-section muted">
                <p className="tip">
                  字段 Key 创建后不可修改。修改运算符或枚举值后，请同步检查引用该字段的规则配置。
                </p>
              </section>
            </>
          ) : (
            <p className="muted">请从左侧选择字段，或点击「新增字段」</p>
          )}
        </section>
      </div>
    </div>
  );
}
