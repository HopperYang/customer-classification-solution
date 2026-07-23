import { fieldGroups } from '../../constants/labels';
import type { FieldSchema } from '../../types';
import { deriveAgeFacts } from '../../utils/ageFromBirth';
import DynamicFieldInput from './DynamicFieldInput';

interface Props {
  schemas: FieldSchema[];
  facts: Record<string, unknown>;
  customerType: string;
  onChange: (facts: Record<string, unknown>) => void;
}

export default function CustomerFactsForm({ schemas, facts, customerType, onChange }: Props) {
  const schemaMap = new Map(schemas.map((s) => [s.fieldKey, s]));

  const updateField = (key: string, value: unknown) => {
    const next = { ...facts, [key]: value };
    if (key === 'dateOfBirth' || key === 'idCardNumber') {
      const derived = deriveAgeFacts(next);
      if (derived.dateOfBirth) next.dateOfBirth = derived.dateOfBirth;
      if (derived.age != null) next.age = derived.age;
    }
    onChange(next);
  };

  const visibleGroups = fieldGroups.filter((group) => {
    if (group.title === '私人银行') return customerType === 'PRIVATE';
    return true;
  });

  const groupedKeys = new Set(visibleGroups.flatMap((group) => group.fields));
  const extensionFields = schemas
    .map((schema) => schema.fieldKey)
    .filter((key) => schemaMap.has(key) && !groupedKeys.has(key));

  return (
    <div className="customer-facts-form">
      {visibleGroups.map((group) => {
        const fields = group.fields.filter((key) => schemaMap.has(key));
        if (fields.length === 0) return null;

        return (
          <fieldset key={group.title} className="field-group">
            <legend>{group.title}</legend>
            <div className="field-grid">
              {fields.map((key) => {
                const schema = schemaMap.get(key)!;
                const derivedAge = key === 'age' || schema.valueSource === 'derived';
                return (
                  <label key={key} className="field-card">
                    <span className="field-label">{schema.displayName}</span>
                    <DynamicFieldInput
                      schema={schema}
                      value={facts[key]}
                      disabled={derivedAge}
                      onChange={(v) => updateField(key, v)}
                    />
                    {derivedAge && (
                      <span className="muted field-hint">由出生日期或身份证自动计算（周岁）</span>
                    )}
                    {key === 'dateOfBirth' && (
                      <span className="muted field-hint">也可由 18 位身份证自动带出</span>
                    )}
                  </label>
                );
              })}
            </div>
          </fieldset>
        );
      })}

      {extensionFields.length > 0 && (
        <fieldset className="field-group">
          <legend>扩展字段</legend>
          <div className="field-grid">
            {extensionFields.map((key) => {
              const schema = schemaMap.get(key)!;
              const derivedAge = key === 'age' || schema.valueSource === 'derived';
              return (
                <label key={key} className="field-card">
                  <span className="field-label">{schema.displayName}</span>
                  <DynamicFieldInput
                    schema={schema}
                    value={facts[key]}
                    disabled={derivedAge}
                    onChange={(v) => updateField(key, v)}
                  />
                </label>
              );
            })}
          </div>
        </fieldset>
      )}
    </div>
  );
}
