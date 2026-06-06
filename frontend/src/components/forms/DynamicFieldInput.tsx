import { labelEnum } from '../../constants/labels';
import type { FieldSchema } from '../../types';

interface Props {
  schema: FieldSchema;
  value: unknown;
  onChange: (value: unknown) => void;
  disabled?: boolean;
}

export default function DynamicFieldInput({ schema, value, onChange, disabled }: Props) {
  const { fieldKey, dataType, enumValues } = schema;

  if (dataType === 'BOOLEAN') {
    return (
      <label className="checkbox field-inline">
        <input
          type="checkbox"
          checked={Boolean(value)}
          disabled={disabled}
          onChange={(e) => onChange(e.target.checked)}
        />
        {value ? '是' : '否'}
      </label>
    );
  }

  if (dataType === 'ENUM' && enumValues?.length) {
    return (
      <select
        value={String(value ?? '')}
        disabled={disabled}
        onChange={(e) => onChange(e.target.value)}
      >
        <option value="">请选择</option>
        {enumValues.map((v) => (
          <option key={v} value={v}>
            {labelEnum(fieldKey, v)}
          </option>
        ))}
      </select>
    );
  }

  if (fieldKey === 'blacklistRegions') {
    const selected = Array.isArray(value) ? (value as string[]) : [];
    return (
      <div className="checkbox-group">
        {enumValues?.map((v) => (
          <label key={v} className="checkbox field-inline">
            <input
              type="checkbox"
              checked={selected.includes(v)}
              disabled={disabled}
              onChange={(e) => {
                const next = e.target.checked
                  ? [...selected, v]
                  : selected.filter((x) => x !== v);
                onChange(next);
              }}
            />
            {labelEnum(fieldKey, v)}
          </label>
        ))}
      </div>
    );
  }

  if (dataType === 'NUMBER') {
    return (
      <input
        type="number"
        value={value === undefined || value === null ? '' : Number(value)}
        disabled={disabled}
        onChange={(e) =>
          onChange(e.target.value === '' ? undefined : Number(e.target.value))
        }
      />
    );
  }

  return (
    <input
      type="text"
      value={String(value ?? '')}
      disabled={disabled}
      onChange={(e) => onChange(e.target.value)}
    />
  );
}
