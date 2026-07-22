import { useCallback, useEffect, useMemo, useState } from 'react';
import { api } from '../api/client';
import { operatorLabels } from '../constants/labels';
import type { EnumItem, FieldSchema } from '../types';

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

/** 获客渠道等：配置时只维护中文名，不录入英文名 */
const CHINESE_LABEL_ONLY_FIELDS = new Set(['CUSTOMER_REFERRAL_CHANNEL']);

const emptyForm = (): FieldSchema => ({
  fieldKey: '',
  displayName: '',
  dataType: 'NUMBER',
  operators: [...OPERATORS_BY_TYPE.NUMBER],
  enumValues: [],
  enumItems: [],
  valueSource: '',
});

function toItems(schema: FieldSchema): EnumItem[] {
  const chineseOnly = CHINESE_LABEL_ONLY_FIELDS.has(schema.fieldKey);
  if (schema.enumItems && schema.enumItems.length > 0) {
    return schema.enumItems.map((i) => ({
      code: i.code,
      // 空中文名不要静默用 code 冒充展示名（获客渠道曾因此显示成 0/1/2/3）
      labelChinese: i.labelChinese?.trim() ? i.labelChinese : '',
      labelEnglish: chineseOnly ? '' : (i.labelEnglish ?? ''),
      enabled: i.enabled !== false,
    }));
  }
  return (schema.enumValues ?? []).map((code) => ({
    code,
    labelChinese: '',
    labelEnglish: '',
    enabled: true,
  }));
}

/** 系统自动生成枚举 code：已有项均为数字则递增，否则 ITEM_n */
function nextEnumCode(items: EnumItem[]): string {
  const codes = items.map((i) => i.code);
  const numeric = codes.filter((c) => /^\d+$/.test(c)).map(Number);
  if (codes.length === 0 || numeric.length === codes.length) {
    const max = numeric.length > 0 ? Math.max(...numeric) : -1;
    return String(max + 1);
  }
  let n = items.length + 1;
  let code = `ITEM_${n}`;
  while (codes.includes(code)) {
    n += 1;
    code = `ITEM_${n}`;
  }
  return code;
}

function snapshotForm(schema: FieldSchema): string {
  const items = (schema.enumItems ?? []).map((i) => ({
    code: i.code,
    labelChinese: i.labelChinese ?? '',
    labelEnglish: i.labelEnglish ?? '',
    enabled: i.enabled !== false,
  }));
  return JSON.stringify({
    fieldKey: schema.fieldKey,
    displayName: schema.displayName,
    dataType: schema.dataType,
    operators: [...(schema.operators ?? [])].sort(),
    valueSource: schema.valueSource ?? '',
    enumItems: items,
  });
}

export default function FieldSchemasAdminPage() {
  const [schemas, setSchemas] = useState<FieldSchema[]>([]);
  const [selectedKey, setSelectedKey] = useState<string | null>(null);
  const [form, setForm] = useState<FieldSchema>(emptyForm());
  const [isNew, setIsNew] = useState(false);
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [newEnumZh, setNewEnumZh] = useState('');
  const [newEnumEn, setNewEnumEn] = useState('');
  /** 选中/加载后的基线，用于判断是否有未保存改动 */
  const [baseline, setBaseline] = useState('');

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
  const chineseLabelOnly = CHINESE_LABEL_ONLY_FIELDS.has(form.fieldKey);

  const enumItems = form.enumItems ?? [];
  const previewCode = nextEnumCode(enumItems);
  const dirty = isNew || snapshotForm(form) !== baseline;
  const canSave = !saving && (isNew || (!!selectedKey && dirty));

  const addEnumItem = () => {
    const labelZh = newEnumZh.trim();
    if (!labelZh) {
      setError('请填写中文名');
      return;
    }
    const code = nextEnumCode(enumItems);
    if (enumItems.some((i) => i.code === code)) {
      setError(`自动生成的 code 冲突: ${code}`);
      return;
    }
    const item: EnumItem = {
      code,
      labelChinese: labelZh,
      labelEnglish: chineseLabelOnly ? '' : newEnumEn.trim(),
      enabled: true,
    };
    const nextItems = [...enumItems, item];
    updateForm({
      enumItems: nextItems,
      enumValues: nextItems.filter((i) => i.enabled).map((i) => i.code),
    });
    setNewEnumZh('');
    setNewEnumEn('');
    setError('');
    setMessage(`已加入枚举（编码 ${code}），请保存字段；再到对应 ENUM 评分规则中调整得分`);
  };

  const selectSchema = (schema: FieldSchema) => {
    setIsNew(false);
    setSelectedKey(schema.fieldKey);
    const next = {
      ...schema,
      enumValues: schema.enumValues ?? [],
      enumItems: toItems(schema),
    };
    setForm(next);
    setBaseline(snapshotForm(next));
    setMessage('');
    setError('');
  };

  const startCreate = () => {
    setIsNew(true);
    setSelectedKey(null);
    const next = emptyForm();
    setForm(next);
    setBaseline(snapshotForm(next));
    setMessage('');
    setError('');
  };

  const updateForm = (patch: Partial<FieldSchema>) => {
    setForm((prev) => {
      const next = { ...prev, ...patch };
      if (patch.dataType && patch.dataType !== prev.dataType) {
        next.operators = [...(OPERATORS_BY_TYPE[patch.dataType] ?? ['EQ'])];
        next.enumValues = [];
        next.enumItems = [];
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

  const updateEnumItem = (index: number, patch: Partial<EnumItem>) => {
    const nextItems = enumItems.map((item, i) => (i === index ? { ...item, ...patch } : item));
    updateForm({
      enumItems: nextItems,
      enumValues: nextItems.filter((i) => i.enabled).map((i) => i.code),
    });
  };

  const removeEnumItem = (index: number) => {
    const nextItems = enumItems.filter((_, i) => i !== index);
    updateForm({
      enumItems: nextItems,
      enumValues: nextItems.filter((i) => i.enabled).map((i) => i.code),
    });
  };

  const validateLocally = (): string | null => {
    if (!form.fieldKey.trim()) return '字段 Key 不能为空';
    if (isNew && !/^[a-z][a-zA-Z0-9_]*$/.test(form.fieldKey)) {
      return '字段 Key 须以小写字母开头，仅含字母、数字、下划线';
    }
    if (!form.displayName.trim()) return '显示名称不能为空';
    if (form.operators.length === 0) return '至少选择一个运算符';
    if (form.dataType === 'ENUM' && enumItems.filter((i) => i.enabled).length === 0) {
      return 'ENUM 类型须配置至少一个启用的枚举值';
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
      const items =
        form.dataType === 'ENUM'
          ? chineseLabelOnly
            ? enumItems.map((i) => ({ ...i, labelEnglish: '' }))
            : enumItems
          : [];
      const payload: FieldSchema = {
        ...form,
        enumItems: items,
        enumValues: form.dataType === 'ENUM' ? items.filter((i) => i.enabled).map((i) => i.code) : [],
      };
      if (isNew) {
        const created = await api.createFieldSchema(payload);
        setMessage('字段已创建');
        setIsNew(false);
        setSelectedKey(created.fieldKey);
        const next = { ...created, enumItems: toItems(created), enumValues: created.enumValues ?? [] };
        setForm(next);
        setBaseline(snapshotForm(next));
      } else {
        const updated = await api.updateFieldSchema(form.fieldKey, payload);
        const next = { ...updated, enumItems: toItems(updated), enumValues: updated.enumValues ?? [] };
        setForm(next);
        setBaseline(snapshotForm(next));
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
          <button type="button" onClick={save} disabled={!canSave}>
            {saving ? '保存中...' : isNew ? '创建字段' : '保存修改'}
          </button>
        </div>
      </div>

      <p className="muted page-intro">
        配置规则引擎可用的客户事实字段。ENUM 字段可维护动态枚举列表（如职业）；枚举得分在对应「枚举评分规则」中调整。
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
                    placeholder="例如 jobTitle"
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
                <section className="rule-section enum-manage-section">
                  <h4>动态枚举列表</h4>
                  <p className="muted">
                    {chineseLabelOnly
                      ? '获客渠道：填写中文名即可，编码由系统自动生成；暂不录入英文名。添加后保存字段，再到枚举评分规则中调分。'
                      : '填写中文名（及英文名）后添加；编码由系统自动生成。添加后请保存字段。'}
                  </p>

                  <div className="enum-composer">
                    <div className="enum-block-head">
                      <strong>新增枚举</strong>
                      <span className="muted">填写后加入下方列表，最后记得保存字段</span>
                    </div>
                    <div className="enum-composer-fields">
                      <label>
                        编码 (自动)
                        <input value={previewCode} readOnly disabled aria-label="自动生成的编码" />
                      </label>
                      <label>
                        中文名
                        <input
                          value={newEnumZh}
                          placeholder={chineseLabelOnly ? '亲友推荐奖励计划' : '自由职业'}
                          onChange={(e) => setNewEnumZh(e.target.value)}
                        />
                      </label>
                      {!chineseLabelOnly && (
                        <label>
                          英文名
                          <input
                            value={newEnumEn}
                            placeholder="Freelancer"
                            onChange={(e) => setNewEnumEn(e.target.value)}
                          />
                        </label>
                      )}
                      <div className="enum-composer-actions">
                        <button type="button" onClick={addEnumItem} disabled={!newEnumZh.trim()}>
                          添加到列表
                        </button>
                      </div>
                    </div>
                  </div>

                  <div className="enum-existing">
                    <div className="enum-block-head">
                      <strong>已有枚举</strong>
                      <span className="muted">{enumItems.length} 项</span>
                    </div>
                    {enumItems.length === 0 ? (
                      <p className="muted enum-empty">暂无枚举项，请先在上方添加</p>
                    ) : (
                      <div className="enum-existing-table-wrap">
                        <table className="enum-existing-table">
                          <thead>
                            <tr>
                              <th scope="col">编码 (code)</th>
                              <th scope="col">中文名</th>
                              {!chineseLabelOnly && <th scope="col">英文名</th>}
                              <th scope="col">启用</th>
                              <th scope="col">操作</th>
                            </tr>
                          </thead>
                          <tbody>
                            {enumItems.map((item, index) => (
                              <tr key={item.code}>
                                <td>
                                  <code className="enum-code-cell">{item.code}</code>
                                </td>
                                <td>
                                  <input
                                    aria-label={`中文名 ${item.code}`}
                                    value={item.labelChinese}
                                    onChange={(e) =>
                                      updateEnumItem(index, { labelChinese: e.target.value })
                                    }
                                  />
                                </td>
                                {!chineseLabelOnly && (
                                  <td>
                                    <input
                                      aria-label={`英文名 ${item.code}`}
                                      value={item.labelEnglish ?? ''}
                                      onChange={(e) =>
                                        updateEnumItem(index, { labelEnglish: e.target.value })
                                      }
                                    />
                                  </td>
                                )}
                                <td className="enum-col-center">
                                  <input
                                    type="checkbox"
                                    aria-label={`启用 ${item.code}`}
                                    checked={item.enabled}
                                    onChange={(e) =>
                                      updateEnumItem(index, { enabled: e.target.checked })
                                    }
                                  />
                                </td>
                                <td className="enum-col-center">
                                  <button
                                    type="button"
                                    className="btn-danger"
                                    onClick={() => removeEnumItem(index)}
                                  >
                                    删除
                                  </button>
                                </td>
                              </tr>
                            ))}
                          </tbody>
                        </table>
                      </div>
                    )}
                  </div>
                </section>
              )}

              <section className="rule-section muted">
                <p className="tip">
                  字段 Key 创建后不可修改。新增枚举后请到引用该字段的枚举评分规则中调整得分（未配置默认 0 分）。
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
