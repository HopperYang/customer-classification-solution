import type {
  EffectiveRuleSet,
  EnumScore,
  FieldSchema,
  RatingResponse,
  RiskLevelConfig,
  Rule,
  RuleRevisionCompare,
  RuleRevisionDetail,
  RuleRevisionSummary,
  ValidationResult,
  City,
  Branch,
  ScoreMapping,
  ChangeRequest,
  AppNotification,
  SpecialCityForceConfig,
} from '../types';

const TOKEN_KEY = 'rating_token';

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

export function setToken(token: string): void {
  localStorage.setItem(TOKEN_KEY, token);
}

export function clearToken(): void {
  localStorage.removeItem(TOKEN_KEY);
}

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const token = getToken();
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    ...(options.headers as Record<string, string>),
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const response = await fetch(path, { ...options, headers });
  if (response.status === 401) {
    clearToken();
    window.location.href = '/login';
    throw new Error('Unauthorized');
  }
  if (!response.ok) {
    const body = await response.json().catch(() => ({}));
    const detail = body.message || body.error || body.detail;
    if (response.status === 403) {
      throw new Error(detail || '没有权限执行此操作');
    }
    throw new Error(detail || `请求失败 (${response.status})`);
  }
  if (response.status === 204) {
    return undefined as T;
  }
  return response.json();
}

export const api = {
  login: (username: string, password: string) =>
    request<{
      token: string;
      username: string;
      userId: string;
      role: string;
      authorities: string[];
    }>('/api/auth/login', {
      method: 'POST',
      body: JSON.stringify({ username, password }),
    }),

  me: () =>
    request<{
      token: string;
      username: string;
      userId: string;
      role: string;
      authorities: string[];
    }>('/api/auth/me'),

  fieldSchemas: () => request<FieldSchema[]>('/api/field-schemas'),

  adminFieldSchemas: () => request<FieldSchema[]>('/api/admin/field-schemas'),

  createFieldSchema: (schema: FieldSchema) =>
    request<FieldSchema>('/api/admin/field-schemas', {
      method: 'POST',
      body: JSON.stringify(schema),
    }),

  updateFieldSchema: (fieldKey: string, schema: FieldSchema) =>
    request<FieldSchema>(`/api/admin/field-schemas/${encodeURIComponent(fieldKey)}`, {
      method: 'PUT',
      body: JSON.stringify(schema),
    }),

  missingEnumScores: (fieldKey: string, enumScores: EnumScore[]) =>
    request<{ fieldKey: string; missingCodes: string[]; defaultScoreIfMissing: number; message: string }>(
      `/api/admin/field-schemas/${encodeURIComponent(fieldKey)}/missing-enum-scores`,
      {
        method: 'POST',
        body: JSON.stringify({ enumScores }),
      },
    ),

  effectiveRules: (type: string) =>
    request<EffectiveRuleSet>(`/api/rulesets/${type}/effective`),

  riskLevelConfigs: () => request<RiskLevelConfig[]>('/api/risk-level-configs'),

  validateRules: (customerType: string, rules: Rule[]) =>
    request<ValidationResult>('/api/v1/rules/validate', {
      method: 'POST',
      body: JSON.stringify({ customerType, rules }),
    }),

  updateRule: (id: string, rule: Rule) =>
    request<ChangeRequest>(`/api/rules/${id}`, {
      method: 'PUT',
      body: JSON.stringify(rule),
    }),

  createRule: (rule: Rule) =>
    request<Rule>('/api/rules', {
      method: 'POST',
      body: JSON.stringify(rule),
    }),

  listCities: (q?: string) =>
    request<City[]>(`/api/metadata/cities${q ? `?q=${encodeURIComponent(q)}` : ''}`),

  listBranches: (q?: string) =>
    request<Branch[]>(`/api/metadata/branches${q ? `?q=${encodeURIComponent(q)}` : ''}`),

  saveBranch: (mscode: string, branch: Branch) =>
    request<Branch>(`/api/metadata/branches/${encodeURIComponent(mscode)}`, {
      method: 'PUT',
      body: JSON.stringify(branch),
    }),

  getOccupations: () => request<FieldSchema>('/api/metadata/occupations'),

  saveOccupations: (schema: FieldSchema) =>
    request<FieldSchema>('/api/metadata/occupations', {
      method: 'PUT',
      body: JSON.stringify(schema),
    }),

  listScoreMappings: () => request<ScoreMapping[]>('/api/metadata/score-mappings'),

  saveScoreMapping: (id: string, mapping: ScoreMapping) =>
    request<ScoreMapping>(`/api/metadata/score-mappings/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: JSON.stringify(mapping),
    }),

  listMetadataRiskLevels: () => request<RiskLevelConfig[]>('/api/metadata/risk-levels'),

  saveRiskLevel: (code: string, config: RiskLevelConfig) =>
    request<RiskLevelConfig>(`/api/metadata/risk-levels/${encodeURIComponent(code)}`, {
      method: 'PUT',
      body: JSON.stringify(config),
    }),

  getSpecialCities: () => request<SpecialCityForceConfig>('/api/metadata/special-cities'),

  saveSpecialCities: (config: SpecialCityForceConfig) =>
    request<ChangeRequest>('/api/metadata/special-cities', {
      method: 'PUT',
      body: JSON.stringify(config),
    }),

  listPendingChangeRequests: () => request<ChangeRequest[]>('/api/change-requests/pending'),

  approveChangeRequest: (id: string, comment?: string) =>
    request<ChangeRequest>(`/api/change-requests/${encodeURIComponent(id)}/approve`, {
      method: 'POST',
      body: JSON.stringify({ comment: comment ?? '' }),
    }),

  rejectChangeRequest: (id: string, comment: string) =>
    request<ChangeRequest>(`/api/change-requests/${encodeURIComponent(id)}/reject`, {
      method: 'POST',
      body: JSON.stringify({ comment }),
    }),

  listNotifications: () => request<AppNotification[]>('/api/notifications'),

  markNotificationRead: (id: string) =>
    request<void>(`/api/notifications/${encodeURIComponent(id)}/read`, { method: 'POST' }),

  getRuleRevisions: (ruleId: string) =>
    request<RuleRevisionSummary[]>(`/api/rules/${ruleId}/revisions`),

  getRuleRevision: (revisionId: string) =>
    request<RuleRevisionDetail>(`/api/rules/revisions/${revisionId}`),

  compareRuleRevisions: (fromRevisionId: string, toRevisionId: string) =>
    request<RuleRevisionCompare>(
      `/api/rules/revisions/compare?from=${encodeURIComponent(fromRevisionId)}&to=${encodeURIComponent(toRevisionId)}`,
    ),

  previewRating: (body: {
    requestId: string;
    customerId: string;
    customerType: string;
    facts: Record<string, unknown>;
  }) =>
    request<RatingResponse>('/api/v1/rating/preview', {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  evaluateRating: (body: {
    requestId: string;
    customerId: string;
    customerType: string;
    facts: Record<string, unknown>;
  }) =>
    request<RatingResponse>('/api/v1/rating/evaluate', {
      method: 'POST',
      body: JSON.stringify(body),
    }),
};
