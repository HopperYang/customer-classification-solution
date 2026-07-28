import { useEffect, useMemo, useRef, useState } from 'react';

export interface CityOption {
  cityCode: string;
  cityName: string;
}

interface Props {
  options: CityOption[];
  value: string[];
  onChange: (codes: string[]) => void;
  placeholder?: string;
}

/**
 * 下拉多选：选项来自支行所在城市；展示「城市名（城市码）」。
 */
export default function CityMultiSelect({
  options,
  value,
  onChange,
  placeholder = '请选择城市',
}: Props) {
  const [open, setOpen] = useState(false);
  const [q, setQ] = useState('');
  const rootRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const onDoc = (e: MouseEvent) => {
      if (!rootRef.current?.contains(e.target as Node)) setOpen(false);
    };
    document.addEventListener('mousedown', onDoc);
    return () => document.removeEventListener('mousedown', onDoc);
  }, []);

  const selected = useMemo(() => new Set(value), [value]);

  const filtered = useMemo(() => {
    const keyword = q.trim().toLowerCase();
    if (!keyword) return options;
    return options.filter(
      (o) =>
        o.cityCode.toLowerCase().includes(keyword) ||
        o.cityName.toLowerCase().includes(keyword),
    );
  }, [options, q]);

  const summary = useMemo(() => {
    if (value.length === 0) return placeholder;
    const labels = value.map((code) => {
      const opt = options.find((o) => o.cityCode === code);
      return opt ? `${opt.cityName}（${opt.cityCode}）` : code;
    });
    if (labels.length <= 2) return labels.join('、');
    return `已选 ${labels.length} 个城市`;
  }, [value, options, placeholder]);

  const toggle = (code: string) => {
    if (selected.has(code)) {
      onChange(value.filter((c) => c !== code));
    } else {
      onChange([...value, code]);
    }
  };

  const selectAllFiltered = () => {
    const next = new Set(value);
    filtered.forEach((o) => next.add(o.cityCode));
    onChange([...next]);
  };

  const clearAll = () => onChange([]);

  return (
    <div className="city-multi-select" ref={rootRef}>
      <button
        type="button"
        className={`city-multi-select-trigger ${open ? 'open' : ''} ${value.length ? '' : 'empty'}`}
        onClick={() => setOpen((v) => !v)}
        aria-expanded={open}
      >
        <span className="city-multi-select-summary">{summary}</span>
        <span className="city-multi-select-caret" aria-hidden>
          ▾
        </span>
      </button>

      {open && (
        <div className="city-multi-select-panel">
          <div className="city-multi-select-toolbar">
            <input
              type="search"
              placeholder="搜索城市名或城市码"
              value={q}
              onChange={(e) => setQ(e.target.value)}
              autoFocus
            />
            <button type="button" className="btn-secondary btn-small" onClick={selectAllFiltered}>
              全选
            </button>
            <button type="button" className="btn-secondary btn-small" onClick={clearAll}>
              清空
            </button>
          </div>
          <div className="city-multi-select-list" role="listbox" aria-multiselectable>
            {filtered.length === 0 ? (
              <p className="muted city-multi-select-empty">无匹配城市（请先在支行中维护所在城市）</p>
            ) : (
              filtered.map((o) => (
                <label key={o.cityCode} className="city-multi-select-option checkbox field-inline">
                  <input
                    type="checkbox"
                    checked={selected.has(o.cityCode)}
                    onChange={() => toggle(o.cityCode)}
                  />
                  <span className="city-multi-select-name">{o.cityName}</span>
                  <code className="city-multi-select-code">{o.cityCode}</code>
                </label>
              ))
            )}
          </div>
          {value.length > 0 && (
            <div className="city-multi-select-chips">
              {value.map((code) => {
                const opt = options.find((o) => o.cityCode === code);
                return (
                  <button
                    key={code}
                    type="button"
                    className="city-chip"
                    onClick={() => toggle(code)}
                    title="点击移除"
                  >
                    {opt ? `${opt.cityName}（${code}）` : code}
                    <span aria-hidden>×</span>
                  </button>
                );
              })}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
