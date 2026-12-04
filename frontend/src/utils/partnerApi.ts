import type { PartnerPlan } from '../api/partnerApi';

export const PARTNER_PLAN_LABELS: Record<PartnerPlan, string> = {
  FREE: 'Miễn phí',
  PRO: 'Chuyên nghiệp',
  ENTERPRISE: 'Doanh nghiệp',
};

export const PARTNER_PLAN_DEFAULTS: Record<PartnerPlan, { rateLimitPerMinute: number; dailyQuota: number }> = {
  FREE: { rateLimitPerMinute: 30, dailyQuota: 1000 },
  PRO: { rateLimitPerMinute: 120, dailyQuota: 20000 },
  ENTERPRISE: { rateLimitPerMinute: 600, dailyQuota: 200000 },
};

export interface CurlExamplesInput {
  baseUrl: string;
  stationId: number;
  from: string;
  to: string;
  apiKeyPlaceholder?: string;
}

export interface CurlExample {
  id: string;
  title: string;
  description: string;
  command: string;
}

/** Chuẩn hoá base URL khi tạo ví dụ curl (bỏ dấu gạch chéo cuối). */
export function normalizeBaseUrl(baseUrl: string): string {
  const trimmed = baseUrl.trim();
  if (!trimmed) return 'https://aquamekong.vn';
  return trimmed.replace(/\/+$/, '');
}

export function buildPartnerCurlExamples(input: CurlExamplesInput): CurlExample[] {
  const origin = normalizeBaseUrl(input.baseUrl);
  const key = input.apiKeyPlaceholder?.trim() || 'amk_YOUR_PARTNER_KEY';
  const stationId = Math.max(1, Math.floor(input.stationId || 1));
  const from = input.from;
  const to = input.to;

  return [
    {
      id: 'stations',
      title: 'Danh sách trạm quan trắc',
      description: 'Lấy danh sách trạm kèm độ mặn trung bình ngày mới nhất và phân loại mức mặn.',
      command: `curl -sS -H "X-API-Key: ${key}" \\\n  "${origin}/api/partner/v1/stations"`,
    },
    {
      id: 'forecast',
      title: 'Dự báo mới nhất theo trạm',
      description: 'Lấy chuỗi dự báo xâm nhập mặn mới nhất của nhóm cho một trạm.',
      command: `curl -sS -H "X-API-Key: ${key}" \\\n  "${origin}/api/partner/v1/forecasts/station/${stationId}"`,
    },
    {
      id: 'daily',
      title: 'Số đo trung bình theo ngày',
      description: 'Tổng hợp trung bình, min, max theo ngày (giờ VN). Luôn mở khi chưa có dữ liệu thô RYNAN.',
      command: `curl -sS -H "X-API-Key: ${key}" \\\n  "${origin}/api/partner/v1/measurements/station/${stationId}/daily?from=${from}&to=${to}&metricType=salinity"`,
    },
    {
      id: 'csv-measurements',
      title: 'Xuất CSV số đo trung bình ngày',
      description: 'Xuất file CSV (UTF-8 BOM, dấu phẩy) mở trực tiếp trong Microsoft Excel hoặc LibreOffice Calc.',
      command: `curl -fSL -H "X-API-Key: ${key}" \\\n  -o "measurements-station-${stationId}.csv" \\\n  "${origin}/api/partner/v1/exports/measurements.csv?stationId=${stationId}&from=${from}&to=${to}&metricType=salinity"`,
    },
    {
      id: 'csv-forecasts',
      title: 'Xuất CSV dự báo xâm nhập mặn',
      description: 'Xuất bảng dự báo theo trạm và khoảng ngày dưới dạng CSV UTF-8 có BOM.',
      command: `curl -fSL -H "X-API-Key: ${key}" \\\n  -o "forecasts-station-${stationId}.csv" \\\n  "${origin}/api/partner/v1/exports/forecasts.csv?stationId=${stationId}&from=${from}&to=${to}"`,
    },
  ];
}

/** Kiểm tra sơ bộ URL webhook phía trình duyệt; backend vẫn phân giải DNS để chặn SSRF triệt để. */
export function validateWebhookUrlInput(rawUrl: string): string | null {
  const trimmed = rawUrl.trim();
  if (!trimmed) return 'Vui lòng nhập URL webhook';
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== 'https:') {
      return 'URL webhook bắt buộc dùng giao thức https://';
    }
    const host = parsed.hostname.toLowerCase();
    if (
      host === 'localhost'
      || host === '127.0.0.1'
      || host === '::1'
      || host === '[::1]'
      || host.endsWith('.local')
      || host.endsWith('.localhost')
      || host.endsWith('.internal')
    ) {
      return 'Không được dùng địa chỉ nội bộ hoặc localhost cho webhook';
    }
    return null;
  } catch {
    return 'URL webhook không hợp lệ';
  }
}

export function quotaUsagePercent(used: number, quota: number): number {
  if (quota <= 0) return 0;
  return Math.min(100, Math.round((used / quota) * 100));
}

