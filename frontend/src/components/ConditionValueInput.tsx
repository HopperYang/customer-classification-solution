import { labelEnum } from '../constants/labels';
import type { FieldSchema } from '../types';

export function defaultValueForField(schema: FieldSchema | undefined, operator: string): unknown {
  if (!schema) return '';
  if (schema.dataType === 'BOOLEAN') return true;
  if (operator === 'IN' || operator === 'NOT_IN') return schema.enumValues?.slice(0, 1) ?? [];
  if (operator === 'BETWEEN') return [18, 30];
  if (schema.dataType === 'NUMBER') return 0;
  if (schema.dataType === 'ENUM' && schema.enumValues?.length) return schema.enumValues[0];
  return '';
}

export default function ConditionValueInput({
  schema,
  operator,
  value,
  onChange,
}: {
  schema: FieldSchema | undefined;
  operator: string;
  value: unknown;
  onChange: (value: unknown) => void;
}) {
  if (!schema) {
    return (
      <input
        type="text"
        value={String(value ?? '')}
        onChange={(e) => onChange(e.target.value)}
      />
    );
  }

  if (operator === 'BETWEEN') {
    const range = Array.isArray(value) ? value : [0, 0];
    return (
      <span className="between-inputs">
        <input
          type="number"
          value={range[0] ?? ''}
          onChange={(e) =>
            onChange([e.target.value === '' ? 0 : Number(e.target.value), range[1] ?? 0])
          }
        />
        <span className="range-sep">至</span>
        <input
          type="number"
          value={range[1] ?? ''}
          onChange={(e) =>
            onChange([range[0] ?? 0, e.target.value === '' ? 0 : Number(e.target.value)])
          }
        />
      </span>
    );
  }

  if ((operator === 'IN' || operator === 'NOT_IN') && schema.enumValues?.length) {
    const selected = Array.isArray(value) ? (value as string[]) : [];
    return (
      <div className="checkbox-group inline-checkboxes">
        {schema.enumValues.map((v) => (
          <label key={v} className="checkbox field-inline">
            <input
              type="checkbox"
              checked={selected.includes(v)}
              onChange={(e) => {
                const next = e.target.checked
                  ? [...selected, v]
                  : selected.filter((x) => x !== v);
                onChange(next);
              }}
            />
            {labelEnum(schema.fieldKey, v)}
          </label>
        ))}
      </div>
    );
  }

  if (schema.dataType === 'BOOLEAN') {
    return (
      <select
        value={String(value === true ? 'true' : value === false ? 'false' : '')}
        onChange={(e) => onChange(e.target.value === 'true')}
      >
        <option value="true">是</option>
        <option value="false">否</option>
      </select>
    );
  }

  if (schema.dataType === 'ENUM' && schema.enumValues?.length) {
    return (
      <select value={String(value ?? '')} onChange={(e) => onChange(e.target.value)}>
        {schema.enumValues.map((v) => (
          <option key={v} value={v}>
            {labelEnum(schema.fieldKey, v)}
          </option>
        ))}
      </select>
    );
  }

  if (schema.dataType === 'NUMBER') {
    return (
      <input
        type="number"
        value={value === undefined || value === null ? '' : Number(value)}
        onChange={(e) => onChange(e.target.value === '' ? undefined : Number(e.target.value))}
      />
    );
  }

  return (
    <input type="text" value={String(value ?? '')} onChange={(e) => onChange(e.target.value)} />
  );
}
