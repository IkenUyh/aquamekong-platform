import apiClient, { withFallback } from './client';

export type PartnerPlan = 'FREE' | 'PRO' | 'ENTERPRISE';

export interface PartnerPlanInfo {
  plan: PartnerPlan;
  label: string;
  defaultRateLimitPerMinute: number;
  defaultDailyQuota: number;
}

export interface DeveloperConfig {
  rawMeasurementsEnabled: boolean;
  maxExportDays: number;
  plans: PartnerPlanInfo[];
}

export interface PartnerKey {
  id: number;
  name: string;
  contactEmail?: string | null;
  plan: PartnerPlan;
  keyPrefix: string;
  rateLimitPerMinute: number;
  dailyQuota: number;
  active: boolean;
  revokedAt?: string | null;
  lastUsedAt?: string | null;
  notes?: string | null;
  createdBy?: string | null;
  createdAt: string;
  todayRequests: number;
  todayRateLimited: number;
  last7DaysRequests: number;
  webhookCount: number;
}

export interface CreatePartnerKeyRequest {
  name: string;
  contactEmail?: string;
  plan: PartnerPlan;
  rateLimitPerMinute?: number;
  dailyQuota?: number;
  notes?: string;
}

export interface UpdatePartnerKeyRequest {
  name?: string;
  contactEmail?: string;
  plan?: PartnerPlan;
  rateLimitPerMinute?: number;
  dailyQuota?: number;
  notes?: string;
}

export interface CreatePartnerKeyResponse {
  key: PartnerKey;
  apiKey: string;
}

export interface PartnerUsageDay {
  date: string;
  requestCount: number;
  rateLimitedCount: number;
}

export interface PartnerWebhook {
  id: number;
  apiKeyId: number;
  stationId: number;
  stationCode: string;
  stationName: string;
  url: string;
  threshold: number;
  minThreshold?: number | null;
  active: boolean;
  forecastExceeding: boolean;
  riskUntil?: string | null;
  lastDeliveredAt?: string | null;
  lastStatusCode?: number | null;
  lastError?: string | null;
  createdAt: string;
}

export interface CreatePartnerWebhookRequest {
  stationId: number;
  url: string;
  threshold: number;
  minThreshold?: number | null;
}

export interface UpdatePartnerWebhookRequest {
  url?: string;
  threshold?: number;
  minThreshold?: number | null;
  active?: boolean;
}

export interface CreatePartnerWebhookResponse {
  webhook: PartnerWebhook;
  secret: string;
}

export interface WebhookTestResult {
  delivered: boolean;
  statusCode?: number | null;
  error?: string | null;
}

const DEFAULT_DEVELOPER_CONFIG: DeveloperConfig = {
  rawMeasurementsEnabled: false,
  maxExportDays: 90,
  plans: [
    { plan: 'FREE', label: 'Miễn phí', defaultRateLimitPerMinute: 30, defaultDailyQuota: 1000 },
    { plan: 'PRO', label: 'Chuyên nghiệp', defaultRateLimitPerMinute: 120, defaultDailyQuota: 20000 },
    { plan: 'ENTERPRISE', label: 'Doanh nghiệp', defaultRateLimitPerMinute: 600, defaultDailyQuota: 200000 },
  ],
};

export const developerApi = {
  getConfig: (): Promise<DeveloperConfig> =>
    withFallback(
      apiClient.get<DeveloperConfig>('/developers/config').then((r) => r.data),
      DEFAULT_DEVELOPER_CONFIG,
    ),
};

export const partnerAdminApi = {
  listKeys: () => apiClient.get<PartnerKey[]>('/admin/partner-keys').then((r) => r.data),
  createKey: (data: CreatePartnerKeyRequest) =>
    apiClient.post<CreatePartnerKeyResponse>('/admin/partner-keys', data).then((r) => r.data),
  updateKey: (id: number, data: UpdatePartnerKeyRequest) =>
    apiClient.put<PartnerKey>(`/admin/partner-keys/${id}`, data).then((r) => r.data),
  revokeKey: (id: number) =>
    apiClient.post<PartnerKey>(`/admin/partner-keys/${id}/revoke`).then((r) => r.data),
  getUsage: (id: number, days: number = 14) =>
    apiClient.get<PartnerUsageDay[]>(`/admin/partner-keys/${id}/usage`, { params: { days } }).then((r) => r.data),
  listWebhooks: (keyId: number) =>
    apiClient.get<PartnerWebhook[]>(`/admin/partner-keys/${keyId}/webhooks`).then((r) => r.data),
  createWebhook: (keyId: number, data: CreatePartnerWebhookRequest) =>
    apiClient.post<CreatePartnerWebhookResponse>(`/admin/partner-keys/${keyId}/webhooks`, data).then((r) => r.data),
  updateWebhook: (keyId: number, webhookId: number, data: UpdatePartnerWebhookRequest) =>
    apiClient.put<PartnerWebhook>(`/admin/partner-keys/${keyId}/webhooks/${webhookId}`, data).then((r) => r.data),
  deleteWebhook: (keyId: number, webhookId: number) =>
    apiClient.delete(`/admin/partner-keys/${keyId}/webhooks/${webhookId}`),
  testWebhook: (keyId: number, webhookId: number) =>
    apiClient.post<WebhookTestResult>(`/admin/partner-keys/${keyId}/webhooks/${webhookId}/test`).then((r) => r.data),
};

