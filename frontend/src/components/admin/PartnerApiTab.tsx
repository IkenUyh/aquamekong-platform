import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Check, Copy, RefreshCw, Trash2 } from 'lucide-react';
import { apiErrorMessage, stationApi } from '../../api/client';
import {
  partnerAdminApi,
  type CreatePartnerKeyRequest,
  type PartnerKey,
  type PartnerPlan,
  type PartnerWebhook,
  type WebhookTestResult,
} from '../../api/partnerApi';
import { DataTable, type Column } from '../shared/DataTable';
import { formatDayMonth, formatNumber } from '../../utils/salinity';
import {
  PARTNER_PLAN_DEFAULTS,
  PARTNER_PLAN_LABELS,
  quotaUsagePercent,
  validateWebhookUrlInput,
} from '../../utils/partnerApi';
import { inputClass, labelClass, linkButton, primaryButton, secondaryButton } from './formStyles';

const PLANS: PartnerPlan[] = ['FREE', 'PRO', 'ENTERPRISE'];

const EMPTY_KEY_FORM: CreatePartnerKeyRequest = {
  name: '',
  contactEmail: '',
  plan: 'FREE',
  rateLimitPerMinute: PARTNER_PLAN_DEFAULTS.FREE.rateLimitPerMinute,
  dailyQuota: PARTNER_PLAN_DEFAULTS.FREE.dailyQuota,
  notes: '',
};

function formatShortDateTime(iso?: string | null): string {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return '—';
  const hh = String(d.getHours()).padStart(2, '0');
  const mm = String(d.getMinutes()).padStart(2, '0');
  return `${formatDayMonth(d)} ${hh}:${mm}`;
}

export function PartnerApiTab() {
  const queryClient = useQueryClient();
  const { data: keys = [], isLoading } = useQuery({
    queryKey: ['admin', 'partner-keys'],
    queryFn: partnerAdminApi.listKeys,
  });
  const { data: stations = [] } = useQuery({
    queryKey: ['stations', 'list'],
    queryFn: stationApi.getAllList,
  });

  const [form, setForm] = useState<CreatePartnerKeyRequest>(EMPTY_KEY_FORM);
  const [formError, setFormError] = useState<string | null>(null);
  const [createdKeySecret, setCreatedKeySecret] = useState<{ name: string; apiKey: string } | null>(null);
  const [copiedId, setCopiedId] = useState<string | null>(null);
  const [selectedKeyId, setSelectedKeyId] = useState<number | null>(null);
  const [rowError, setRowError] = useState<string | null>(null);

  // Chỉnh sửa gói/hạn mức của khoá đang chọn
  const [editPlan, setEditPlan] = useState<PartnerPlan>('FREE');
  const [editMinuteLimit, setEditMinuteLimit] = useState<string>('30');
  const [editDailyQuota, setEditDailyQuota] = useState<string>('1000');
  const [editNotes, setEditNotes] = useState<string>('');
  const [editMessage, setEditMessage] = useState<string | null>(null);

  // Form thêm webhook cho khoá đang chọn
  const [whStationId, setWhStationId] = useState<string>('');
  const [whUrl, setWhUrl] = useState<string>('');
  const [whThreshold, setWhThreshold] = useState<string>('4');
  const [whMinThreshold, setWhMinThreshold] = useState<string>('');
  const [whError, setWhError] = useState<string | null>(null);
  const [createdWebhookSecret, setCreatedWebhookSecret] = useState<{ url: string; secret: string } | null>(null);
  const [testResult, setTestResult] = useState<{ id: number; result: WebhookTestResult } | null>(null);

  const selectedKey = keys.find((k) => k.id === selectedKeyId) ?? null;

  const { data: usageDays = [] } = useQuery({
    queryKey: ['admin', 'partner-keys', selectedKeyId, 'usage'],
    queryFn: () => partnerAdminApi.getUsage(selectedKeyId!, 14),
    enabled: selectedKeyId != null,
  });

  const { data: webhooks = [] } = useQuery({
    queryKey: ['admin', 'partner-keys', selectedKeyId, 'webhooks'],
    queryFn: () => partnerAdminApi.listWebhooks(selectedKeyId!),
    enabled: selectedKeyId != null,
  });

  const refreshKeys = () => queryClient.invalidateQueries({ queryKey: ['admin', 'partner-keys'] });

  const selectKey = (k: PartnerKey) => {
    setSelectedKeyId(k.id);
    setEditPlan(k.plan);
    setEditMinuteLimit(String(k.rateLimitPerMinute));
    setEditDailyQuota(String(k.dailyQuota));
    setEditNotes(k.notes ?? '');
    setEditMessage(null);
    setWhError(null);
    setTestResult(null);
    if (!whStationId && stations.length > 0) {
      setWhStationId(String(stations[0].id));
    }
  };

  const copyText = async (id: string, text: string) => {
    try {
      await navigator.clipboard.writeText(text);
      setCopiedId(id);
      window.setTimeout(() => setCopiedId((prev) => (prev === id ? null : prev)), 2000);
    } catch {
      // Clipboard có thể bị chặn trong môi trường không HTTPS
    }
  };

  const createKey = useMutation({
    mutationFn: partnerAdminApi.createKey,
    onSuccess: (res) => {
      setCreatedKeySecret({ name: res.key.name, apiKey: res.apiKey });
      setForm(EMPTY_KEY_FORM);
      setFormError(null);
      refreshKeys();
      selectKey(res.key);
    },
    onError: (e) => setFormError(apiErrorMessage(e)),
  });

  const updateKey = useMutation({
    mutationFn: ({ id, data }: { id: number; data: Parameters<typeof partnerAdminApi.updateKey>[1] }) =>
      partnerAdminApi.updateKey(id, data),
    onSuccess: (updated) => {
      setEditMessage('Đã cập nhật hạn mức khoá');
      setRowError(null);
      refreshKeys();
      selectKey(updated);
    },
    onError: (e) => setRowError(apiErrorMessage(e)),
  });

  const revokeKey = useMutation({
    mutationFn: partnerAdminApi.revokeKey,
    onSuccess: () => {
      setRowError(null);
      refreshKeys();
    },
    onError: (e) => setRowError(apiErrorMessage(e)),
  });

  const createWebhook = useMutation({
    mutationFn: ({ keyId, data }: { keyId: number; data: Parameters<typeof partnerAdminApi.createWebhook>[1] }) =>
      partnerAdminApi.createWebhook(keyId, data),
    onSuccess: (res) => {
      setCreatedWebhookSecret({ url: res.webhook.url, secret: res.secret });
      setWhUrl('');
      setWhMinThreshold('');
      setWhError(null);
      queryClient.invalidateQueries({ queryKey: ['admin', 'partner-keys', selectedKeyId, 'webhooks'] });
      refreshKeys();
    },
    onError: (e) => setWhError(apiErrorMessage(e)),
  });

  const toggleWebhook = useMutation({
    mutationFn: ({ keyId, webhook }: { keyId: number; webhook: PartnerWebhook }) =>
      partnerAdminApi.updateWebhook(keyId, webhook.id, { active: !webhook.active }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'partner-keys', selectedKeyId, 'webhooks'] });
    },
    onError: (e) => setWhError(apiErrorMessage(e)),
  });

  const deleteWebhook = useMutation({
    mutationFn: ({ keyId, webhookId }: { keyId: number; webhookId: number }) =>
      partnerAdminApi.deleteWebhook(keyId, webhookId),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'partner-keys', selectedKeyId, 'webhooks'] });
      refreshKeys();
    },
    onError: (e) => setWhError(apiErrorMessage(e)),
  });

  const testWebhook = useMutation({
    mutationFn: ({ keyId, webhookId }: { keyId: number; webhookId: number }) =>
      partnerAdminApi.testWebhook(keyId, webhookId),
    onSuccess: (result, vars) => {
      setTestResult({ id: vars.webhookId, result });
      queryClient.invalidateQueries({ queryKey: ['admin', 'partner-keys', selectedKeyId, 'webhooks'] });
    },
    onError: (e) => setWhError(apiErrorMessage(e)),
  });

  const handlePlanChange = (plan: PartnerPlan) => {
    const defaults = PARTNER_PLAN_DEFAULTS[plan];
    setForm({
      ...form,
      plan,
      rateLimitPerMinute: defaults.rateLimitPerMinute,
      dailyQuota: defaults.dailyQuota,
    });
  };

  const handleCreateKey = (e: React.FormEvent) => {
    e.preventDefault();
    if (!form.name.trim()) {
      setFormError('Vui lòng nhập tên đối tác hoặc dự án');
      return;
    }
    createKey.mutate({
      ...form,
      name: form.name.trim(),
      contactEmail: form.contactEmail?.trim() || undefined,
      notes: form.notes?.trim() || undefined,
    });
  };

  const handleUpdateKey = (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedKey) return;
    const rateLimitPerMinute = Number(editMinuteLimit);
    const dailyQuota = Number(editDailyQuota);
    if (!Number.isFinite(rateLimitPerMinute) || rateLimitPerMinute < 1 || !Number.isFinite(dailyQuota) || dailyQuota < 1) {
      setRowError('Hạn mức phút và hạn mức ngày phải là số dương');
      return;
    }
    updateKey.mutate({
      id: selectedKey.id,
      data: { plan: editPlan, rateLimitPerMinute, dailyQuota, notes: editNotes },
    });
  };

  const handleCreateWebhook = (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedKey) return;
    const stationId = Number(whStationId || stations[0]?.id);
    if (!stationId) {
      setWhError('Vui lòng chọn trạm quan trắc');
      return;
    }
    const urlError = validateWebhookUrlInput(whUrl);
    if (urlError) {
      setWhError(urlError);
      return;
    }
    const threshold = Number(whThreshold);
    const minThreshold = whMinThreshold.trim() ? Number(whMinThreshold) : undefined;
    if (!Number.isFinite(threshold) || threshold <= 0 || threshold > 40) {
      setWhError('Ngưỡng độ mặn phải lớn hơn 0 và tối đa 40‰');
      return;
    }
    if (minThreshold !== undefined && (!Number.isFinite(minThreshold) || minThreshold < 0 || minThreshold >= threshold)) {
      setWhError('Cận dưới phải lớn hơn hoặc bằng 0 và nhỏ hơn ngưỡng trên');
      return;
    }
    createWebhook.mutate({
      keyId: selectedKey.id,
      data: { stationId, url: whUrl.trim(), threshold, minThreshold },
    });
  };

  const columns: Column<PartnerKey>[] = [
    {
      key: 'name',
      header: 'Đối tác / Khoá',
      render: (k) => (
        <div>
          <p className="font-semibold text-gray-800">{k.name}</p>
          <p className="text-xs text-gray-500 font-mono">
            {k.keyPrefix}…
            {k.contactEmail ? <span className="font-sans text-gray-400"> · {k.contactEmail}</span> : null}
          </p>
        </div>
      ),
    },
    {
      key: 'plan',
      header: 'Gói',
      render: (k) => (
        <div>
          <p className="font-medium text-gray-800">{PARTNER_PLAN_LABELS[k.plan]}</p>
          <p className="text-xs text-gray-400 num">{formatNumber(k.rateLimitPerMinute, 0)}/phút</p>
        </div>
      ),
    },
    {
      key: 'quota',
      header: 'Hôm nay / Hạn mức',
      render: (k) => {
        const pct = quotaUsagePercent(k.todayRequests, k.dailyQuota);
        return (
          <div className="min-w-[130px]">
            <div className="flex items-center justify-between text-xs num">
              <span className="font-medium text-gray-800">{formatNumber(k.todayRequests, 0)}</span>
              <span className="text-gray-400">/ {formatNumber(k.dailyQuota, 0)}</span>
            </div>
            <div className="mt-1 h-1.5 w-full rounded-full bg-gray-100 overflow-hidden">
              <div className="h-full bg-primary" style={{ width: `${pct}%` }} />
            </div>
            {k.todayRateLimited > 0 && (
              <p className="mt-0.5 text-[11px] text-gray-500 num">429 hôm nay: {formatNumber(k.todayRateLimited, 0)}</p>
            )}
          </div>
        );
      },
    },
    {
      key: 'usage7d',
      header: '7 ngày / Webhook',
      render: (k) => (
        <div className="text-xs text-gray-600 num">
          <p>{formatNumber(k.last7DaysRequests, 0)} lượt</p>
          <p className="text-gray-400">{k.webhookCount} webhook</p>
        </div>
      ),
    },
    {
      key: 'status',
      header: 'Trạng thái',
      render: (k) => (
        <div className="text-xs">
          <span className={`inline-flex items-center gap-1.5 font-medium ${k.active ? 'text-primary-700' : 'text-gray-400'}`}>
            <span className={`dot ${k.active ? 'bg-primary' : 'bg-gray-300'}`} />
            {k.active ? 'Hoạt động' : 'Đã thu hồi'}
          </span>
          <p className="text-[11px] text-gray-400 mt-0.5">Dùng cuối: {formatShortDateTime(k.lastUsedAt)}</p>
        </div>
      ),
    },
    {
      key: 'actions',
      header: 'Thao tác',
      align: 'right',
      render: (k) => (
        <div className="flex items-center justify-end gap-3" onClick={(e) => e.stopPropagation()}>
          <button type="button" onClick={() => selectKey(k)} className={`${linkButton} text-primary-700`}>
            Chi tiết
          </button>
          {k.active && (
            <button
              type="button"
              disabled={revokeKey.isPending}
              onClick={() => {
                if (window.confirm(`Thu hồi API key "${k.name}" (${k.keyPrefix}…)? Các hệ thống đang dùng khoá này sẽ bị từ chối ngay.`)) {
                  revokeKey.mutate(k.id);
                }
              }}
              className={`${linkButton} text-red-600`}
            >
              Thu hồi
            </button>
          )}
        </div>
      ),
    },
  ];

  return (
    <div className="space-y-6">
      {createdKeySecret && (
        <div className="card border-primary-300 bg-primary-50/40 p-4 space-y-2" role="status">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <p className="text-sm font-semibold text-gray-900">
                Đã cấp API key cho &ldquo;{createdKeySecret.name}&rdquo;
              </p>
              <p className="text-xs text-gray-600">
                Sao chép khoá ngay bây giờ. Hệ thống chỉ lưu bản băm nên không thể xem lại khoá này sau khi đóng thông báo.
              </p>
            </div>
            <button type="button" onClick={() => setCreatedKeySecret(null)} className={secondaryButton}>
              Đã lưu khoá
            </button>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <code className="flex-1 min-w-[240px] rounded border border-gray-300 bg-white px-3 py-2 text-xs font-mono text-gray-900 break-all">
              {createdKeySecret.apiKey}
            </code>
            <button
              type="button"
              onClick={() => copyText('new-api-key', createdKeySecret.apiKey)}
              className={primaryButton}
            >
              {copiedId === 'new-api-key' ? <Check className="w-4 h-4 mr-1.5" /> : <Copy className="w-4 h-4 mr-1.5" />}
              {copiedId === 'new-api-key' ? 'Đã sao chép' : 'Sao chép'}
            </button>
          </div>
        </div>
      )}

      <div className="grid grid-cols-1 xl:grid-cols-3 gap-6">
        <form onSubmit={handleCreateKey} className="card p-5 space-y-4 self-start">
          <div>
            <h3 className="font-semibold text-gray-900">Cấp API key đối tác</h3>
            <p className="text-xs text-gray-500 mt-0.5">
              Khoá chỉ đọc trên tiền tố <code>/api/partner/v1/**</code>, tách biệt hoàn toàn với tài khoản người dùng.
            </p>
          </div>
          <div>
            <label htmlFor="pk-name" className={labelClass}>Tên doanh nghiệp / dự án</label>
            <input
              id="pk-name"
              required
              maxLength={120}
              placeholder="VD: HTX Nông nghiệp Mỹ Tho"
              value={form.name}
              onChange={(e) => setForm({ ...form, name: e.target.value })}
              className={inputClass}
            />
          </div>
          <div>
            <label htmlFor="pk-email" className={labelClass}>Email liên hệ (tuỳ chọn)</label>
            <input
              id="pk-email"
              type="email"
              maxLength={255}
              placeholder="tech@doitac.vn"
              value={form.contactEmail ?? ''}
              onChange={(e) => setForm({ ...form, contactEmail: e.target.value })}
              className={inputClass}
            />
          </div>
          <div>
            <label htmlFor="pk-plan" className={labelClass}>Gói sử dụng</label>
            <select
              id="pk-plan"
              value={form.plan}
              onChange={(e) => handlePlanChange(e.target.value as PartnerPlan)}
              className={inputClass}
            >
              {PLANS.map((p) => (
                <option key={p} value={p}>
                  {PARTNER_PLAN_LABELS[p]} ({PARTNER_PLAN_DEFAULTS[p].rateLimitPerMinute}/phút · {formatNumber(PARTNER_PLAN_DEFAULTS[p].dailyQuota, 0)}/ngày)
                </option>
              ))}
            </select>
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label htmlFor="pk-rpm" className={labelClass}>Giới hạn / phút</label>
              <input
                id="pk-rpm"
                type="number"
                min={1}
                max={100000}
                required
                value={form.rateLimitPerMinute ?? ''}
                onChange={(e) => setForm({ ...form, rateLimitPerMinute: Number(e.target.value) })}
                className={`${inputClass} num`}
              />
            </div>
            <div>
              <label htmlFor="pk-daily" className={labelClass}>Hạn mức / ngày</label>
              <input
                id="pk-daily"
                type="number"
                min={1}
                max={10000000}
                required
                value={form.dailyQuota ?? ''}
                onChange={(e) => setForm({ ...form, dailyQuota: Number(e.target.value) })}
                className={`${inputClass} num`}
              />
            </div>
          </div>
          <div>
            <label htmlFor="pk-notes" className={labelClass}>Ghi chú (tuỳ chọn)</label>
            <textarea
              id="pk-notes"
              rows={2}
              maxLength={1000}
              value={form.notes ?? ''}
              onChange={(e) => setForm({ ...form, notes: e.target.value })}
              className={inputClass}
            />
          </div>
          {formError && (
            <p role="alert" className="text-sm text-red-600 bg-red-50 border border-red-200 rounded-lg px-3 py-2">
              {formError}
            </p>
          )}
          <button type="submit" disabled={createKey.isPending} className={primaryButton}>
            Cấp API key
          </button>
        </form>

        <div className="xl:col-span-2 flex flex-col gap-3 min-h-[400px]">
          <div className="flex items-center justify-between">
            <p className="text-sm text-gray-600">
              {isLoading ? 'Đang tải danh sách khoá...' : `Tổng ${keys.length} API key đối tác. Bấm vào một dòng để xem lượt dùng và webhook.`}
            </p>
            <button type="button" onClick={refreshKeys} className={secondaryButton} title="Làm mới">
              <RefreshCw className="w-4 h-4" />
            </button>
          </div>
          {rowError && (
            <p role="alert" className="text-sm text-red-600 bg-red-50 border border-red-200 rounded-lg px-3 py-2">
              {rowError}
            </p>
          )}
          <div className="flex-1">
            <DataTable
              data={keys}
              columns={columns}
              keyExtractor={(k) => k.id}
              selectedRowKey={selectedKeyId}
              onRowClick={selectKey}
              emptyText="Chưa có API key đối tác nào"
            />
          </div>
        </div>
      </div>

      {selectedKey && (
        <div className="grid grid-cols-1 xl:grid-cols-3 gap-6">
          <div className="card p-5 space-y-5">
            <div>
              <h3 className="font-semibold text-gray-900">Chi tiết khoá: {selectedKey.name}</h3>
              <p className="text-xs text-gray-500 font-mono mt-0.5">{selectedKey.keyPrefix}…</p>
            </div>

            <form onSubmit={handleUpdateKey} className="space-y-3 border-b border-gray-200 pb-4">
              <div>
                <label htmlFor="edit-plan" className={labelClass}>Gói</label>
                <select
                  id="edit-plan"
                  value={editPlan}
                  onChange={(e) => {
                    const p = e.target.value as PartnerPlan;
                    setEditPlan(p);
                    setEditMinuteLimit(String(PARTNER_PLAN_DEFAULTS[p].rateLimitPerMinute));
                    setEditDailyQuota(String(PARTNER_PLAN_DEFAULTS[p].dailyQuota));
                  }}
                  className={inputClass}
                >
                  {PLANS.map((p) => (
                    <option key={p} value={p}>{PARTNER_PLAN_LABELS[p]}</option>
                  ))}
                </select>
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label htmlFor="edit-rpm" className={labelClass}>Giới hạn / phút</label>
                  <input
                    id="edit-rpm"
                    type="number"
                    min={1}
                    value={editMinuteLimit}
                    onChange={(e) => setEditMinuteLimit(e.target.value)}
                    className={`${inputClass} num`}
                  />
                </div>
                <div>
                  <label htmlFor="edit-daily" className={labelClass}>Hạn mức / ngày</label>
                  <input
                    id="edit-daily"
                    type="number"
                    min={1}
                    value={editDailyQuota}
                    onChange={(e) => setEditDailyQuota(e.target.value)}
                    className={`${inputClass} num`}
                  />
                </div>
              </div>
              <div>
                <label htmlFor="edit-notes" className={labelClass}>Ghi chú</label>
                <input
                  id="edit-notes"
                  value={editNotes}
                  onChange={(e) => setEditNotes(e.target.value)}
                  className={inputClass}
                />
              </div>
              {editMessage && <p className="text-xs text-primary-700">{editMessage}</p>}
              <button type="submit" disabled={updateKey.isPending} className={secondaryButton}>
                Lưu hạn mức
              </button>
            </form>

            <div>
              <h4 className="text-sm font-semibold text-gray-800 mb-2">Lượt dùng 14 ngày gần nhất</h4>
              {usageDays.length === 0 ? (
                <p className="text-xs text-gray-500">Chưa phát sinh lượt gọi nào trong 14 ngày qua.</p>
              ) : (
                <div className="border border-gray-200 rounded-md overflow-hidden">
                  <table className="w-full text-xs text-left">
                    <thead className="bg-gray-50 text-gray-500 border-b border-gray-200">
                      <tr>
                        <th className="px-3 py-2">Ngày</th>
                        <th className="px-3 py-2 text-right">Hợp lệ</th>
                        <th className="px-3 py-2 text-right">Bị chặn 429</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-gray-100 num">
                      {usageDays.map((u) => (
                        <tr key={u.date}>
                          <td className="px-3 py-1.5 text-gray-700">{formatDayMonth(new Date(`${u.date}T00:00:00`))}</td>
                          <td className="px-3 py-1.5 text-right text-gray-900 font-medium">{formatNumber(u.requestCount, 0)}</td>
                          <td className="px-3 py-1.5 text-right text-gray-500">{formatNumber(u.rateLimitedCount, 0)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          </div>

          <div className="xl:col-span-2 card p-5 space-y-4">
            <div>
              <h3 className="font-semibold text-gray-900">Webhook cảnh báo dự báo vượt ngưỡng</h3>
              <p className="text-xs text-gray-500 mt-0.5">
                Chạy trong cùng lượt <code>StationWatchJob</code>, chỉ gửi POST khi trạng thái vượt ngưỡng thay đổi và ký HMAC-SHA256. Chỉ nhận URL <code>https://</code> công khai.
              </p>
            </div>

            {createdWebhookSecret && (
              <div className="border border-primary-300 bg-primary-50/40 rounded-lg p-3 space-y-2" role="status">
                <div className="flex items-center justify-between gap-2">
                  <p className="text-xs font-semibold text-gray-900">
                    Secret ký HMAC cho {createdWebhookSecret.url} (chỉ hiện một lần)
                  </p>
                  <button
                    type="button"
                    onClick={() => setCreatedWebhookSecret(null)}
                    className="text-xs text-gray-600 hover:underline"
                  >
                    Đóng
                  </button>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <code className="flex-1 min-w-[200px] rounded border border-gray-300 bg-white px-2.5 py-1.5 text-xs font-mono break-all">
                    {createdWebhookSecret.secret}
                  </code>
                  <button
                    type="button"
                    onClick={() => copyText('new-wh-secret', createdWebhookSecret.secret)}
                    className={secondaryButton}
                  >
                    {copiedId === 'new-wh-secret' ? 'Đã sao chép' : 'Sao chép'}
                  </button>
                </div>
              </div>
            )}

            <form onSubmit={handleCreateWebhook} className="grid grid-cols-1 md:grid-cols-4 gap-3 items-end border-b border-gray-200 pb-4">
              <div>
                <label htmlFor="wh-station" className={labelClass}>Trạm theo dõi</label>
                <select
                  id="wh-station"
                  value={whStationId || String(stations[0]?.id ?? '')}
                  onChange={(e) => setWhStationId(e.target.value)}
                  className={inputClass}
                >
                  {stations.map((s) => (
                    <option key={s.id} value={s.id}>{s.name} ({s.code})</option>
                  ))}
                </select>
              </div>
              <div className="md:col-span-2">
                <label htmlFor="wh-url" className={labelClass}>URL nhận webhook (HTTPS)</label>
                <input
                  id="wh-url"
                  type="url"
                  required
                  placeholder="https://api.doitac.vn/hooks/aquamekong"
                  value={whUrl}
                  onChange={(e) => setWhUrl(e.target.value)}
                  className={inputClass}
                />
              </div>
              <div className="grid grid-cols-2 gap-2">
                <div>
                  <label htmlFor="wh-threshold" className={labelClass}>Ngưỡng (‰)</label>
                  <input
                    id="wh-threshold"
                    type="number"
                    step="0.1"
                    min="0.1"
                    max="40"
                    required
                    value={whThreshold}
                    onChange={(e) => setWhThreshold(e.target.value)}
                    className={`${inputClass} num`}
                  />
                </div>
                <div>
                  <label htmlFor="wh-min" className={labelClass}>Cận dưới</label>
                  <input
                    id="wh-min"
                    type="number"
                    step="0.1"
                    min="0"
                    max="40"
                    placeholder="—"
                    value={whMinThreshold}
                    onChange={(e) => setWhMinThreshold(e.target.value)}
                    className={`${inputClass} num`}
                  />
                </div>
              </div>
              <div className="md:col-span-4 flex flex-wrap items-center justify-between gap-2">
                {whError ? (
                  <p role="alert" className="text-xs text-red-600">{whError}</p>
                ) : <span />}
                <button
                  type="submit"
                  disabled={!selectedKey.active || createWebhook.isPending}
                  className={primaryButton}
                >
                  Đăng ký webhook
                </button>
              </div>
            </form>

            {testResult && (
              <p className="text-xs text-gray-700 bg-gray-50 border border-gray-200 rounded-md px-3 py-2">
                Kết quả thử webhook #{testResult.id}:{' '}
                {testResult.result.delivered
                  ? `Thành công (HTTP ${testResult.result.statusCode})`
                  : `Thất bại (${testResult.result.error || `HTTP ${testResult.result.statusCode}`})`}
              </p>
            )}

            {webhooks.length === 0 ? (
              <p className="text-sm text-gray-500">Khoá này chưa đăng ký webhook nào.</p>
            ) : (
              <div className="divide-y divide-gray-100 border border-gray-200 rounded-md">
                {webhooks.map((w) => (
                  <div key={w.id} className="p-3 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                    <div className="min-w-0 space-y-1">
                      <div className="flex flex-wrap items-center gap-2 text-xs">
                        <span className="font-semibold text-gray-900">{w.stationName}</span>
                        <span className="text-gray-500 num">
                          {w.minThreshold != null ? `${w.minThreshold}–${w.threshold}‰` : `> ${w.threshold}‰`}
                        </span>
                        <span className={`inline-flex items-center gap-1 ${w.active ? 'text-primary-700' : 'text-gray-400'}`}>
                          <span className={`dot ${w.active ? 'bg-primary' : 'bg-gray-300'}`} />
                          {w.active ? 'Đang bật' : 'Tạm tắt'}
                        </span>
                      </div>
                      <p className="text-xs font-mono text-gray-600 break-all">{w.url}</p>
                      <p className="text-[11px] text-gray-400">
                        Trạng thái: {w.forecastExceeding ? 'Đang vượt ngưỡng' : 'Bình thường'}
                        {' · '}Gửi cuối: {formatShortDateTime(w.lastDeliveredAt)}
                        {w.lastStatusCode != null ? ` (HTTP ${w.lastStatusCode})` : ''}
                        {w.lastError ? ` · Lỗi: ${w.lastError}` : ''}
                      </p>
                    </div>
                    <div className="flex items-center gap-2 shrink-0">
                      <button
                        type="button"
                        disabled={testWebhook.isPending}
                        onClick={() => testWebhook.mutate({ keyId: selectedKey.id, webhookId: w.id })}
                        className={secondaryButton}
                      >
                        Gửi thử
                      </button>
                      <button
                        type="button"
                        disabled={toggleWebhook.isPending}
                        onClick={() => toggleWebhook.mutate({ keyId: selectedKey.id, webhook: w })}
                        className={secondaryButton}
                      >
                        {w.active ? 'Tắt' : 'Bật'}
                      </button>
                      <button
                        type="button"
                        aria-label={`Xoá webhook ${w.url}`}
                        disabled={deleteWebhook.isPending}
                        onClick={() => deleteWebhook.mutate({ keyId: selectedKey.id, webhookId: w.id })}
                        className="p-2 rounded-md border border-gray-300 text-gray-600 hover:text-red-600 hover:border-red-300"
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}

