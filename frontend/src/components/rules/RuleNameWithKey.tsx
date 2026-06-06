import type { Rule } from '../../types';
import { extractRuleFieldKeys, formatRuleKeyWithFields } from '../../utils/ruleFields';

interface Props {
  name: string;
  ruleKey: string;
  /** 列表项用 compact，详情用 default */
  variant?: 'compact' | 'default';
  rule?: Rule;
}

/** 后台规则 Key 与代码字段名同一行（- 分隔），规则名称在下 */
export default function RuleNameWithKey({ name, ruleKey, variant = 'default', rule }: Props) {
  const fieldKeys = rule ? extractRuleFieldKeys(rule) : [];
  const keyLine = formatRuleKeyWithFields(ruleKey, fieldKeys);

  return (
    <div className={`rule-name-block ${variant}`}>
      <span className="rule-key" title="后台规则 Key 与代码字段名">
        {keyLine}
      </span>
      <span className="rule-display-name">{name}</span>
    </div>
  );
}
