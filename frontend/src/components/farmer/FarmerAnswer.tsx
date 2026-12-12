import React from 'react';
import {
  ChevronRight, CircleCheck, CircleHelp, OctagonX, Square, TriangleAlert, Volume2, type LucideIcon,
} from 'lucide-react';
import type { Crop } from '../../api/cropApi';
import { apiErrorMessage } from '../../api/client';
import type { FieldPlan } from '../../api/fieldApi';
import { useSpeech } from '../../hooks/useSpeech';
import { isNativeApp } from '../../platform';
import type { Station } from '../../types';
import { dayLabel, groupByDay } from '../../utils/actionPlan';
import { BIG_BUTTON, FARMER_DAY_CHIP, farmerDayLabel, farmerVerdict } from '../../utils/farmerMode';
import { formatMeasuredAt, formatNumber, isReporting } from '../../utils/salinity';
import { FERTILIZER_DISCLAIMER } from '../../utils/fertilizerPlan';
import { planSpeech } from '../../utils/speech';
import { Disclaimer } from '../Disclaimer';
import { CropImage } from '../fields/CropImage';

const VERDICT_ICON: Record<ReturnType<typeof farmerVerdict>['icon'], LucideIcon> = {
  ok: CircleCheck,
  warn: TriangleAlert,
  stop: OctagonX,
  unknown: CircleHelp,
};

const pad2 = (n: number) => String(n).padStart(2, '0');
const clock = (ms: number) => {
  const d = new Date(ms);
  return `${pad2(d.getHours())}:${pad2(d.getMinutes())} ${pad2(d.getDate())}/${pad2(d.getMonth() + 1)}`;
};

/** Nút "Đọc to": chỉ hiện khi máy có giọng tiếng Việt; không có thì một dòng nhắc ngắn */
function ReadAloud({ plan }: { plan: FieldPlan }) {
  const { status, speaking, toggle } = useSpeech();
  if (status === 'loading') return null;
  if (status === 'unsupported') {
    return (
      <p className="text-lg text-gray-600">
        {isNativeApp ? 'Bản app chưa đọc to được. Mở trang web trên Chrome để nghe đọc.'
          : 'Máy này chưa có giọng đọc tiếng Việt nên chưa đọc to được.'}
      </p>
    );
  }
  const Icon = speaking ? Square : Volume2;
  return (
    <button type="button" onClick={() => toggle(planSpeech(plan))} aria-pressed={speaking}
      className={`${BIG_BUTTON} inline-flex items-center justify-center gap-2 bg-primary text-white`}>
      <Icon className="h-6 w-6" aria-hidden="true" />
      {speaking ? 'Dừng đọc' : 'Đọc to'}
    </button>
  );
}

/** Một dòng lựa chọn bấm được: nhãn nhỏ, giá trị đậm, "Đổi" ở cuối (cả dòng là nút, cao ≥ 56px) */
function ChoiceRow({ label, value, media, onClick }: {
  label: string; value: string; media?: React.ReactNode; onClick: () => void;
}) {
  return (
    <button type="button" onClick={onClick} aria-label={`Đổi ${label.toLowerCase()}, đang chọn ${value}`}
      className="flex min-h-14 w-full items-center gap-3 px-4 py-2 text-left transition-colors duration-150 hover:bg-gray-50 active:bg-gray-100 focus-visible:outline focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-primary">
      {media}
      <span className="min-w-0 flex-1">
        <span className="block text-lg leading-tight text-gray-600">{label}</span>
        <span className="block truncate text-xl font-semibold text-gray-900">{value}</span>
      </span>
      <span className="inline-flex shrink-0 items-center text-lg font-semibold text-primary">
        Đổi<ChevronRight className="h-5 w-5" aria-hidden="true" />
      </span>
    </button>
  );
}

/**
 * Màn hình trả lời của chế độ Nông dân: thẻ lớn "Lấy nước được / Cẩn thận / Không lấy nước sông / Chưa có số mới"
 * (chữ + biểu tượng, không chỉ màu), câu trả lời của backend, việc cần làm theo ngày, 8 ô ngày, đọc to. Trạm và cây
 * đang chọn nằm ngay dưới tiêu đề, mỗi thứ đổi được bằng một lần bấm.
 */
export function FarmerAnswer({
  plan, isLoading, error, crop, station, fieldName, updatedAt, onChangeStation, onChangeCrop, onRetry,
}: {
  plan: FieldPlan | null | undefined;
  isLoading: boolean;
  error: unknown;
  crop: Crop | undefined;
  station: Station | undefined;
  /** Đang dùng ruộng đã khai */
  fieldName?: string;
  updatedAt: number;
  onChangeStation: () => void;
  onChangeCrop: () => void;
  onRetry: () => void;
}) {
  const header = (
    <div className="space-y-3">
      <div>
        <h1 className="text-2xl font-bold text-gray-900 text-balance">Tuần này lấy nước được không?</h1>
        {fieldName && <p className="mt-1 text-lg text-gray-700">Ruộng {fieldName}</p>}
      </div>
      <div className="divide-y-2 divide-gray-100 overflow-hidden rounded-xl border-2 border-gray-200 bg-white">
        <ChoiceRow label="Trạm" value={station?.name ?? 'Đang tải...'} onClick={onChangeStation} />
        <ChoiceRow label="Cây trồng / vật nuôi" value={crop?.name ?? 'Đang tải...'} onClick={onChangeCrop}
          media={crop && <CropImage code={crop.code} name={crop.name} className="h-11 w-11 shrink-0 rounded-lg text-lg outline outline-1 -outline-offset-1 outline-black/10" />} />
      </div>
    </div>
  );

  if (isLoading) {
    return (
      <section className="space-y-4">
        {header}
        <p className="text-lg text-gray-700" role="status">Đang xem tình hình nước...</p>
      </section>
    );
  }

  if (error || !plan) {
    return (
      <section className="space-y-4">
        {header}
        <div className="rounded-xl border-2 border-gray-300 bg-white p-4 text-lg text-gray-800">
          {error
            ? <p>Chưa lấy được kế hoạch: {apiErrorMessage(error, 'mất kết nối tới máy chủ.')}</p>
            : <p>Chưa lập được kế hoạch cho {crop ? crop.name.toLowerCase() : 'cây này'} hôm nay: giai đoạn hiện tại chưa có ngưỡng mặn.</p>}
        </div>
        {error != null && (
          <button type="button" onClick={onRetry} className={`${BIG_BUTTON} w-full bg-primary text-white sm:w-auto`}>Thử lại</button>
        )}
      </section>
    );
  }

  const verdict = farmerVerdict(plan.verdict);
  const Icon = VERDICT_ICON[verdict.icon];
  const { groups, takeWater } = groupByDay(plan);
  const days = plan.waterPlan?.days ?? [];
  const today = days[0]?.date ?? '';
  const aquaculture = crop?.category === 'AQUACULTURE';
  const hasFertilizer = plan.actions.some((a) => a.source === 'FERTILIZER');

  return (
    <section className="space-y-6">
      {header}

      <div role="status" className={`flex items-center gap-4 rounded-2xl border-2 p-5 ${verdict.card}`}>
        <Icon className="h-14 w-14 shrink-0" strokeWidth={2.25} aria-hidden="true" />
        <p className="text-3xl font-bold leading-tight">{verdict.label}</p>
      </div>
      <p className="text-xl font-medium leading-relaxed text-gray-900 num">{plan.headline}</p>

      <ReadAloud plan={plan} />

      {(groups.length > 0 || takeWater) && (
        <div className="space-y-3">
          <h2 className="text-2xl font-bold text-gray-900">Việc cần làm</h2>
          <ol className="space-y-3">
            {groups.map((g) => (
              <li key={g.date} className="rounded-xl border-2 border-gray-200 bg-white p-3">
                <p className="text-lg font-bold text-gray-900 num">{g.label}</p>
                <ul className="mt-1 space-y-1.5">
                  {g.actions.map((a, idx) => (
                    <li key={`${a.kind}-${a.from}-${a.source}-${idx}`} className="text-lg leading-relaxed text-gray-900 num">
                      {a.priority === 'HIGH' && <span className="font-bold text-red-800">Quan trọng: </span>}
                      {a.message}
                    </li>
                  ))}
                </ul>
              </li>
            ))}
          </ol>
          {takeWater && <p className="text-lg leading-relaxed text-gray-800 num">{takeWater.message}.</p>}
          {hasFertilizer && <p className="text-base text-gray-600">{FERTILIZER_DISCLAIMER}</p>}
        </div>
      )}

      {days.length > 0 && (
        <div className="space-y-3">
          <h2 className="text-2xl font-bold text-gray-900">Từng ngày</h2>
          <ul className="grid grid-cols-2 gap-2 sm:grid-cols-4">
            {days.map((d) => (
              <li key={d.date} className={`rounded-xl border-2 px-3 py-2 ${FARMER_DAY_CHIP[d.status]}`}>
                <p className="text-lg num">{dayLabel(d.date, today)}</p>
                <p className="text-lg font-bold leading-snug">{farmerDayLabel(d, aquaculture)}</p>
                {d.salinity != null && <p className="text-lg num">{formatNumber(d.salinity)}‰</p>}
              </li>
            ))}
          </ul>
        </div>
      )}

      <p className="text-lg text-gray-700 num">
        {station?.lastMeasuredAt
          ? `Trạm ${station.name}: ${isReporting(station.lastMeasuredAt) ? 'số đo mới nhất' : 'mất tín hiệu, số đo cuối'} ${formatMeasuredAt(station.lastMeasuredAt)}.`
          : station ? `Trạm ${station.name}: chưa có số đo.` : null}
        {updatedAt > 0 && ` Cập nhật lúc ${clock(updatedAt)}.`}
      </p>
      <Disclaimer large />
    </section>
  );
}
