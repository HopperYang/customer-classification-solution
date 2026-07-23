import { labelEnum } from '../../constants/labels';
import type { FieldSchema } from '../../types';

interface Props {
  schema: FieldSchema;
  value: unknown;
  onChange: (value: unknown) => void;
  disabled?: boolean;
}

function enumOptions(schema: FieldSchema): { code: string; label: string }[] {
  if (schema.enumItems?.length) {
    return schema.enumItems
      .filter((i) => i.enabled !== false)
      .map((i) => ({
        code: i.code,
        label: i.labelChinese || labelEnum(schema.fieldKey, i.code),
      }));
  }
  return (schema.enumValues ?? []).map((code) => ({
    code,
    label: labelEnum(schema.fieldKey, code),
  }));
}

export default function DynamicFieldInput({ schema, value, onChange, disabled }: Props) {
  const { fieldKey, dataType } = schema;
  const options = enumOptions(schema);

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

  if (dataType === 'ENUM' && options.length) {
    return (
      <select
        value={String(value ?? '')}
        disabled={disabled}
        onChange={(e) => onChange(e.target.value)}
      >
        <option value="">请选择</option>
        {options.map((opt) => (
          <option key={opt.code} value={opt.code}>
            {opt.label}
          </option>
        ))}
      </select>
    );
  }

  if (fieldKey === 'blacklistRegions') {
    const selected = Array.isArray(value) ? (value as string[]) : [];
    return (
      <div className="checkbox-group">
        {options.map((opt) => (
          <label key={opt.code} className="checkbox field-inline">
            <input
              type="checkbox"
              checked={selected.includes(opt.code)}
              disabled={disabled}
              onChange={(e) => {
                const next = e.target.checked
                  ? [...selected, opt.code]
                  : selected.filter((x) => x !== opt.code);
                onChange(next);
              }}
            />
            {opt.label}
          </label>
        ))}
      </div>
    );
  }

  if (dataType === 'DATE') {
    return (
      <input
        type="date"
        value={String(value ?? '')}
        disabled={disabled}
        onChange={(e) => onChange(e.target.value === '' ? undefined : e.target.value)}
      />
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
