import type { Crop } from '../../api/cropApi';
import type { FieldProfile } from '../../api/fieldApi';
import { stageSegments } from '../../utils/cropSchedule';
import { pondLine, stageLine } from '../../utils/fieldCard';
import { thresholdText } from '../../utils/fieldForm';
import { formatNumber } from '../../utils/salinity';
import { watchStatus } from '../../utils/watchStatus';
import { ActionPlanBlock } from './ActionPlanBlock';
import { Disclaimer } from '../Disclaimer';
import { CropImage } from './CropImage';
import { ExposureBlock } from './ExposureBlock';
import { FertilizerBlock } from './FertilizerBlock';
import { SowingCalendarBlock } from './SowingCalendarBlock';
import { StageBar } from './StageBar';
import { WaterPlanBlock } from './WaterPlanBlock';

export function FieldCard({ field: f, crop, onEdit, onRemove, busy }: {
  field: FieldProfile;
  crop: Crop | undefined;
  onEdit: () => void;
  onRemove: () => void;
  busy: boolean;
}) {
  const segments = crop ? stageSegments(crop, f.varietyDays) : [];
  const status = f.threshold != null && f.outlook
    ? watchStatus({ threshold: f.threshold, minThreshold: f.minThreshold, outlook: f.outlook })
    : null;
  const limit = thresholdText(f.threshold, f.minThreshold);
  const stage = stageLine(f, crop, segments.length > 0);
  const subtitle = [f.cropName + (f.variety ? ` ${f.variety}` : ''), f.areaHa != null ? `${formatNumber(f.areaHa)} ha` : null]
    .filter(Boolean).join(' · ');

  return (
    <article className="card overflow-hidden">
      <div className="flex items-start gap-3 p-4 pb-3">
        <CropImage code={f.cropCode} name={f.cropName} className="h-16 w-16 shrink-0 rounded-lg" />
        <div className="min-w-0 flex-1">
          <div className="flex items-baseline gap-2">
            <h3 className="font-semibold text-gray-900 truncate">{f.name}</h3>
            {f.mine && <span className="shrink-0 text-[11px] font-medium text-primary">Ruộng của bạn</span>}
          </div>
          <p className="text-sm text-gray-500 num truncate">{subtitle}</p>
          {stage && <p className="mt-0.5 text-sm text-gray-700 num">{stage}</p>}
        </div>
      </div>

      <div className="space-y-3 px-4 pb-3">
        {segments.length > 0 && !f.stage?.beforePlanting && (
          <StageBar segments={segments} day={f.stage?.day ?? null} currentCode={f.stage?.pastHarvest ? null : f.stage?.code ?? null} />
        )}

        <div className="space-y-0.5 text-sm">
          {f.stationName == null ? (
            <p className="text-gray-700">Trạm đã bị xoá, bấm Sửa để chọn lại trạm.</p>
          ) : (
            <p className="text-gray-500 num">
              Trạm {f.stationName}
              {limit && <> · {limit.charAt(0).toUpperCase() + limit.slice(1)}</>}
            </p>
          )}
          {f.threshold == null && (
            <p className="text-gray-500">Chưa có nguồn ngưỡng mặn cho loài này; có thể tự đặt ngưỡng ở mục Trạm theo dõi.</p>
          )}
          {/* Đang vượt ngưỡng thì nói ngay; trong ngưỡng thì câu này để trong phần chi tiết */}
          {status?.exceeding && <p className="num font-medium text-red-700">{status.text}</p>}
        </div>

        <ActionPlanBlock field={f} className="border-t border-gray-100 pt-3" />
        <WaterPlanBlock field={f} crop={crop} part="days" disclaimer={false} className="border-t border-gray-100 pt-3" />
        <SowingCalendarBlock field={f} disclaimer={false} className="border-t border-gray-100 pt-3" />
        {/* Một lời nhắc cho cả kế hoạch nước và lịch gieo, thay vì mỗi khối một lần */}
        {f.stationId != null && <Disclaimer />}

        {/* Nông dân cần biết tuần này làm gì; số liệu tính toán gập lại, ai cần mới mở */}
        <details className="group border-t border-gray-100 pt-3">
          <summary className="flex cursor-pointer list-none items-center gap-1 text-sm font-medium text-primary [&::-webkit-details-marker]:hidden">
            <svg viewBox="0 0 20 20" className="h-4 w-4 transition-transform group-open:rotate-90" aria-hidden="true">
              <path d="M7 5l6 5-6 5" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
            </svg>
            <span className="group-open:hidden">Xem chi tiết</span>
            <span className="hidden group-open:inline">Ẩn chi tiết</span>
            <span className="font-normal text-gray-500">: mặn đã chịu, thiệt hại, nước cần trữ, bón phân</span>
          </summary>
          <div className="mt-3 space-y-3">
            {(status && !status.exceeding) || f.hasPond || (f.mine && f.notified) ? (
              <div className="space-y-0.5 text-sm">
                {status && !status.exceeding && <p className="num text-gray-500">{status.text}</p>}
                {f.hasPond && <p className="text-gray-500 num">{pondLine(f, crop)}</p>}
                {f.mine && f.notified && <p className="text-xs text-gray-400">Bạn nhận thông báo khi trạm vượt ngưỡng của ruộng này.</p>}
              </div>
            ) : null}
            <ExposureBlock field={f} className="border-t border-gray-100 pt-3" />
            <WaterPlanBlock field={f} crop={crop} part="details" className="border-t border-gray-100 pt-3" />
            <FertilizerBlock field={f} crop={crop} className="border-t border-gray-100 pt-3" />
          </div>
        </details>
      </div>

      <div className="flex gap-4 border-t border-gray-100 px-4 py-2">
        <button type="button" onClick={onEdit} className="text-sm font-medium text-primary hover:underline">Sửa</button>
        <button type="button" disabled={busy} onClick={onRemove} className="text-sm font-medium text-gray-500 hover:text-red-700">Xoá</button>
      </div>
    </article>
  );
}
