/** 出生日期 / 身份证 → 周岁（与后端 CustomerFactEnricher 对齐） */

const BIRTH_PATTERN = /^(\d{4})[-/.]?(\d{2})[-/.]?(\d{2})$/;

export function parseBirthDate(raw: unknown): Date | null {
  if (raw == null || raw === '') return null;
  const trimmed = String(raw).trim();
  const m = BIRTH_PATTERN.exec(trimmed);
  if (!m) return null;
  const y = Number(m[1]);
  const mo = Number(m[2]);
  const d = Number(m[3]);
  const date = new Date(y, mo - 1, d);
  if (date.getFullYear() !== y || date.getMonth() !== mo - 1 || date.getDate() !== d) {
    return null;
  }
  return date;
}

export function parseBirthFromIdCard(idCard: unknown): Date | null {
  if (idCard == null) return null;
  const digits = String(idCard).replace(/\s/g, '');
  if (digits.length < 14) return null;
  return parseBirthDate(digits.slice(6, 14));
}

export function formatBirthDate(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

/** 周岁：未到当年生日则减一岁。 */
export function ageInYears(birth: Date, today: Date = new Date()): number | null {
  if (birth > today) return null;
  let age = today.getFullYear() - birth.getFullYear();
  const beforeBirthday =
    today.getMonth() < birth.getMonth() ||
    (today.getMonth() === birth.getMonth() && today.getDate() < birth.getDate());
  if (beforeBirthday) age -= 1;
  return age;
}

/** 根据 facts 解析出生日期与年龄；优先显式 dateOfBirth。 */
export function deriveAgeFacts(facts: Record<string, unknown>): {
  dateOfBirth?: string;
  age?: number;
} {
  let birth = parseBirthDate(facts.dateOfBirth);
  if (!birth) {
    birth = parseBirthFromIdCard(facts.idCardNumber);
  }
  if (!birth) return {};
  const age = ageInYears(birth);
  return {
    dateOfBirth: formatBirthDate(birth),
    age: age ?? undefined,
  };
}
