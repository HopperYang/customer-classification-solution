import { useEffect, useState } from 'react';
import { api } from '../api/client';
import type { FieldSchema, RiskLevelConfig, Rule } from '../types';
import ScoreRuleEditor from './ScoreRuleEditor';
import { applyScoreRuleForm, parseScoreRuleForm } from '../utils/scoreRuleForm';

interface Props {
  rule: Rule;
  schemas: FieldSchema[];
  onChange: (rule: Rule) => void;
}

const FALLBACK_LEVELS = ['R1_LOW', 'R2_MEDIUM', 'R3_HIGH', 'R4_VERY_HIGH', 'R5_PROHIBITED'];

/**
 * 强制定级规则（监管/黑名单等）：可改触发条件与强制等级。
 */
export default function ForceLevelRuleEditor({ rule, schemas, onChange }: Props) {
  const [levels, setLevels] = useState<RiskLevelConfig[]>([]);
  const riskLevel = String(rule.action?.riskLevel ?? 'R3_HIGH');
  const stopFurther = rule.action?.stopFurtherEvaluation !== false;

  useEffect(() => {
    api
      .listMetadataRiskLevels()
      .then(setLevels)
      .catch(() => setLevels([]));
  }, []);

  const levelOptions =
    levels.length > 0 ? levels.map((l) => l.riskLevel) : FALLBACK_LEVELS;

  const patchAction = (patch: Record<string, unknown>) => {
    onChange({
      ...rule,
      action: {
        type: 'FORCE_RISK_LEVEL',
        riskLevel,
        stopFurtherEvaluation: stopFurther,
        ...(rule.action ?? {}),
        ...patch,
      },
    });
  };

  /** 条件编辑复用 ScoreRuleEditor，但写回时保留 FORCE_RISK_LEVEL */
  const onConditionChange = (updated: Rule) => {
    const form = parseScoreRuleForm(updated);
    const withScoreShape = applyScoreRuleForm(rule, form);
    onChange({
      ...withScoreShape,
      action: {
        type: 'FORCE_RISK_LEVEL',
        riskLevel,
        stopFurtherEvaluation: stopFurther,
        transferLimit: rule.action?.transferLimit,
      },
    });
  };

  return (
    <div className="force-level-editor">
      <label>
        强制风险等级
        <select value={riskLevel} onChange={(e) => patchAction({ riskLevel: e.target.value })}>
          {levelOptions.map((code) => {
            const cfg = levels.find((l) => l.riskLevel === code);
            return (
              <option key={code} value={code}>
                {cfg ? `${cfg.displayName} (${code})` : code}
              </option>
            );
          })}
        </select>
      </label>
      <label className="checkbox field-inline" style={{ marginTop: 8 }}>
        <input
          type="checkbox"
          checked={stopFurther}
          onChange={(e) => patchAction({ stopFurtherEvaluation: e.target.checked })}
        />
        命中后短路后续评分
      </label>
      <h4 style={{ marginTop: 16 }}>触发条件</h4>
      <ScoreRuleEditor rule={rule} schemas={schemas} onChange={onConditionChange} hideScore />
    </div>
  );
}
