import React, { useMemo, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Check, Copy, ExternalLink } from 'lucide-react';
import { Navbar } from '../components/Navbar';
import { BottomNav } from '../components/BottomNav';
import { stationApi } from '../api/client';
import { developerApi } from '../api/partnerApi';
import { buildPartnerCurlExamples, PARTNER_PLAN_LABELS } from '../utils/partnerApi';
import { formatNumber } from '../utils/salinity';

function isoDateOffset(daysOffset: number): string {
  const d = new Date(Date.now() + daysOffset * 86_400_000);
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

export function DevelopersPage() {
  const { data: config } = useQuery({
    queryKey: ['developers', 'config'],
    queryFn: developerApi.getConfig,
  });
  const { data: stations = [] } = useQuery({
    queryKey: ['stations', 'list'],
    queryFn: stationApi.getAllList,
  });

  const [stationId, setStationId] = useState<number>(1);
  const [fromDate, setFromDate] = useState<string>(() => isoDateOffset(-7));
  const [toDate, setToDate] = useState<string>(() => isoDateOffset(0));
  const [copiedId, setCopiedId] = useState<string | null>(null);

  const origin = useMemo(() => {
    const configured = import.meta.env.VITE_API_BASE_URL as string | undefined;
    if (configured?.trim()) return configured.trim().replace(/\/+$/, '');
    if (typeof window !== 'undefined' && window.location?.origin) return window.location.origin;
    return 'https://aquamekong.vn';
  }, []);

  const effectiveStationId = stations.some((s) => s.id === stationId)
    ? stationId
    : (stations[0]?.id ?? stationId);

  const curlExamples = useMemo(
    () => buildPartnerCurlExamples({
      baseUrl: origin,
      stationId: effectiveStationId,
      from: fromDate,
      to: toDate,
    }),
    [origin, effectiveStationId, fromDate, toDate],
  );

  const copyCommand = async (id: string, text: string) => {
    try {
      await navigator.clipboard.writeText(text);
      setCopiedId(id);
      window.setTimeout(() => setCopiedId((prev) => (prev === id ? null : prev)), 2000);
    } catch {
      // Bỏ qua nếu trình duyệt chặn clipboard
    }
  };

  const rawEnabled = config?.rawMeasurementsEnabled ?? false;
  const maxExportDays = config?.maxExportDays ?? 90;
  const plans = config?.plans ?? [
    { plan: 'FREE' as const, label: 'Miễn phí', defaultRateLimitPerMinute: 30, defaultDailyQuota: 1000 },
    { plan: 'PRO' as const, label: 'Chuyên nghiệp', defaultRateLimitPerMinute: 120, defaultDailyQuota: 20000 },
    { plan: 'ENTERPRISE' as const, label: 'Doanh nghiệp', defaultRateLimitPerMinute: 600, defaultDailyQuota: 200000 },
  ];

  const swaggerUrl = `${origin}/swagger-ui/index.html?urls.primaryName=Partner%20API%20(v1)`;
  const openApiUrl = `${origin}/v3/api-docs/partner`;

  return (
    <div className="flex flex-col h-dvh w-screen bg-[var(--color-bg)]">
      <Navbar />
      <div className="flex-1 overflow-y-auto p-4 lg:p-6">
        <div className="max-w-5xl mx-auto space-y-6 pb-8">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
            <div>
              <h1 className="text-2xl font-semibold text-gray-900">Dành cho nhà phát triển</h1>
              <p className="text-sm text-gray-600 mt-1">
                API chỉ đọc cho doanh nghiệp và dự án tích hợp số liệu độ mặn, dự báo xâm nhập mặn, xuất CSV và webhook cảnh báo.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2 shrink-0">
              <a
                href={swaggerUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="btn-primary gap-1.5"
              >
                Mở Swagger UI
                <ExternalLink className="w-4 h-4" />
              </a>
              <a
                href={openApiUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="btn-secondary gap-1.5"
              >
                OpenAPI JSON
                <ExternalLink className="w-4 h-4" />
              </a>
            </div>
          </div>

          <section className="card p-5 space-y-2">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h2 className="text-base font-semibold text-gray-900">Chính sách dữ liệu cảm biến RYNAN</h2>
              <span className="inline-flex items-center gap-1.5 text-xs font-medium text-gray-700 bg-gray-100 px-2.5 py-1 rounded-full">
                <span className={`dot ${rawEnabled ? 'bg-primary' : 'bg-gray-400'}`} />
                Số đo thô theo giờ: {rawEnabled ? 'Đang bật' : 'Đang tắt'}
              </span>
            </div>
            <p className="text-sm text-gray-600">
              Dữ liệu cảm biến quan trắc thuộc quyền quản lý của RYNAN. Khi chưa có văn bản đồng ý của RYNAN, Partner API chỉ trả về dự báo của nhóm AquaMekong và số đo đã lấy trung bình theo ngày. Các endpoint số đo thô theo giờ (<code>/measurements/station/{'{id}'}/raw</code> và tham số <code>granularity=raw</code> khi xuất CSV) được đặt sau cờ cấu hình <code>PARTNER_RAW_MEASUREMENTS_ENABLED</code> (mặc định tắt, trả mã 403).
            </p>
          </section>

          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
            <section className="card p-5 space-y-3">
              <h2 className="text-base font-semibold text-gray-900">Xác thực và giới hạn lượt gọi</h2>
              <ul className="space-y-2 text-sm text-gray-600 list-disc pl-5">
                <li>
                  Truyền khoá ở header <code>X-API-Key: amk_...</code> cho mọi request dưới tiền tố <code>/api/partner/v1/**</code> (chỉ hỗ trợ <code>GET</code>).
                </li>
                <li>
                  Quản trị viên cấp và thu hồi khoá thủ công trong trang Quản trị. Khoá chỉ hiển thị một lần lúc tạo.
                </li>
                <li>
                  Phản hồi đính kèm header <code>X-RateLimit-Limit</code>, <code>X-RateLimit-Remaining</code>, <code>X-Quota-Daily-Limit</code> và <code>X-Quota-Daily-Remaining</code>.
                </li>
                <li>
                  Vượt giới hạn phút hoặc hạn mức ngày trả HTTP <code>429 Too Many Requests</code> kèm header <code>Retry-After</code> (giây).
                </li>
                <li>
                  Truy vấn khoảng ngày và xuất CSV tối đa <code>{maxExportDays} ngày</code> mỗi lần gọi; file CSV dùng dấu phẩy và mã hoá UTF-8 có BOM để Microsoft Excel hiển thị đúng tiếng Việt.
                </li>
              </ul>
            </section>

            <section className="card p-5 space-y-3">
              <h2 className="text-base font-semibold text-gray-900">Gói và hạn mức mặc định</h2>
              <div className="border border-gray-200 rounded-md overflow-hidden">
                <table className="w-full text-sm text-left">
                  <thead className="bg-gray-50 text-xs text-gray-500 border-b border-gray-200">
                    <tr>
                      <th className="px-3 py-2">Gói</th>
                      <th className="px-3 py-2 text-right">Giới hạn / phút</th>
                      <th className="px-3 py-2 text-right">Hạn mức / ngày</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-gray-100 num">
                    {plans.map((p) => (
                      <tr key={p.plan}>
                        <td className="px-3 py-2 font-medium text-gray-800">
                          {PARTNER_PLAN_LABELS[p.plan] ?? p.label}
                          <span className="ml-1.5 text-xs text-gray-400 font-mono">{p.plan}</span>
                        </td>
                        <td className="px-3 py-2 text-right text-gray-700">{formatNumber(p.defaultRateLimitPerMinute, 0)}</td>
                        <td className="px-3 py-2 text-right text-gray-900 font-medium">{formatNumber(p.defaultDailyQuota, 0)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <p className="text-xs text-gray-500">
                Quản trị viên có thể điều chỉnh hạn mức riêng cho từng khoá khi cấp hoặc cập nhật.
              </p>
            </section>
          </div>

          <section className="card p-5 space-y-4">
            <div className="flex flex-col md:flex-row md:items-end justify-between gap-4">
              <div>
                <h2 className="text-base font-semibold text-gray-900">Ví dụ curl</h2>
                <p className="text-xs text-gray-500 mt-0.5">
                  Chọn trạm và khoảng ngày để lấy lệnh thử trực tiếp với khoá đối tác của bạn.
                </p>
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-3 gap-2">
                <div>
                  <label htmlFor="dev-station" className="field-label">Trạm quan trắc</label>
                  {stations.length > 0 ? (
                    <select
                      id="dev-station"
                      value={effectiveStationId}
                      onChange={(e) => setStationId(Number(e.target.value))}
                      className="field"
                    >
                      {stations.map((s) => (
                        <option key={s.id} value={s.id}>{s.name} (#{s.id})</option>
                      ))}
                    </select>
                  ) : (
                    <input
                      id="dev-station"
                      type="number"
                      min={1}
                      value={stationId}
                      onChange={(e) => setStationId(Number(e.target.value) || 1)}
                      className="field num"
                    />
                  )}
                </div>
                <div>
                  <label htmlFor="dev-from" className="field-label">Từ ngày</label>
                  <input
                    id="dev-from"
                    type="date"
                    value={fromDate}
                    onChange={(e) => setFromDate(e.target.value)}
                    className="field num"
                  />
                </div>
                <div>
                  <label htmlFor="dev-to" className="field-label">Đến ngày</label>
                  <input
                    id="dev-to"
                    type="date"
                    value={toDate}
                    onChange={(e) => setToDate(e.target.value)}
                    className="field num"
                  />
                </div>
              </div>
            </div>

            <div className="space-y-3">
              {curlExamples.map((ex) => (
                <div key={ex.id} className="border border-gray-200 rounded-md p-3.5 space-y-2">
                  <div className="flex items-start justify-between gap-3">
                    <div>
                      <h3 className="text-sm font-semibold text-gray-900">{ex.title}</h3>
                      <p className="text-xs text-gray-500">{ex.description}</p>
                    </div>
                    <button
                      type="button"
                      onClick={() => copyCommand(ex.id, ex.command)}
                      className="btn-secondary px-3 py-1.5 text-xs shrink-0 gap-1"
                    >
                      {copiedId === ex.id ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                      {copiedId === ex.id ? 'Đã sao chép' : 'Sao chép'}
                    </button>
                  </div>
                  <pre className="bg-gray-900 text-gray-100 rounded-md p-3 text-xs font-mono overflow-x-auto">{ex.command}</pre>
                </div>
              ))}
            </div>
          </section>

          <section className="card p-5 space-y-3">
            <h2 className="text-base font-semibold text-gray-900">Webhook cảnh báo và xác thực chữ ký HMAC-SHA256</h2>
            <p className="text-sm text-gray-600">
              Khi dự báo hoặc mức rủi ro vượt ngưỡng (hoặc trở lại bình thường), hệ thống gửi <code>POST</code> tới URL HTTPS đã đăng ký cho khoá (không gọi vào IP nội bộ hay localhost). Mỗi request kèm các header sau:
            </p>
            <div className="grid grid-cols-1 md:grid-cols-2 gap-3 text-xs">
              <div className="border border-gray-200 rounded-md p-3 space-y-1.5 bg-gray-50">
                <p><code>X-AquaMekong-Event</code>: <code>salinity.threshold.exceeded</code>, <code>salinity.threshold.recovered</code>, hoặc <code>webhook.test</code></p>
                <p><code>X-AquaMekong-Delivery</code>: UUID duy nhất cho lần gửi</p>
                <p><code>X-AquaMekong-Timestamp</code>: Unix timestamp (giây)</p>
                <p><code>X-AquaMekong-Signature</code>: <code>sha256=&lt;hex&gt;</code> của chuỗi <code>timestamp + "." + rawBody</code></p>
              </div>
              <pre className="bg-gray-900 text-gray-100 rounded-md p-3 font-mono overflow-x-auto">{`const crypto = require('crypto');
const payload = \`\${headers['x-aquamekong-timestamp']}.\${rawBody}\`;
const expected = 'sha256=' + crypto.createHmac('sha256', secret).update(payload).digest('hex');
const valid = crypto.timingSafeEqual(Buffer.from(expected), Buffer.from(headers['x-aquamekong-signature']));`}</pre>
            </div>
          </section>
        </div>
      </div>
      <BottomNav />
    </div>
  );
}

