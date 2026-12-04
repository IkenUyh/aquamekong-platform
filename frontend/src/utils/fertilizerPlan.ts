import type { FertilizerInfo, StageNutrientRef } from '../api/fertilizerApi';
import { formatVnd } from './exposure';
import { formatDay, formatNumber } from './salinity';

export const FERTILIZER_DISCLAIMER =
  'Đây là gợi ý điều chỉnh dựa trên mặn nước sông, không thay cho phân tích đất.';

/** Tóm tắt thành phần dinh dưỡng, clo và chỉ số muối để hiển thị cạnh tên phân bón */
export function fertilizerSpecLine(f: FertilizerInfo): string {
  const parts: string[] = [];
  if (f.nPct && f.nPct > 0) parts.push(`${formatNumber(f.nPct)}% N`);
  if (f.p2o5Pct && f.p2o5Pct > 0) parts.push(`${formatNumber(f.p2o5Pct)}% P₂O₅`);
  if (f.k2oPct && f.k2oPct > 0) parts.push(`${formatNumber(f.k2oPct)}% K₂O`);
  if (f.caPct && f.caPct > 0) parts.push(`${formatNumber(f.caPct)}% Ca`);
  if (f.hasChloride) parts.push('có clo');
  if (f.saltIndex != null) parts.push(`chỉ số muối ${formatNumber(f.saltIndex, 1)}`);
  return parts.join(' · ');
}

/** Chênh lệch chi phí có dấu: "+1.396.000 đồng", "-50.000 đồng", "Không đổi" */
export function formatCostDelta(deltaVnd: number | null): string | null {
  if (deltaVnd == null) return null;
  if (deltaVnd === 0) return 'Không đổi (0 đồng)';
  return deltaVnd > 0 ? `+${formatVnd(deltaVnd)}` : `-${formatVnd(Math.abs(deltaVnd))}`;
}

/** Định dạng ngày dd/MM/yyyy cho ngày lấy giá mặc định */
export function formatPriceDate(iso: string | null): string | null {
  if (!iso) return null;
  return `${formatDay(iso)}/${iso.slice(0, 4)}`;
}

function rangeText(min: number | null, max: number | null, unit: string): string | null {
  if (min == null || max == null) return null;
  if (min === 0 && max === 0) return null;
  return min === max
    ? `${formatNumber(min)} kg ${unit}/ha`
    : `${formatNumber(min)}–${formatNumber(max)} kg ${unit}/ha`;
}

/**
 * Dòng tham khảo dinh dưỡng của giai đoạn cây hiện tại (ví dụ Lúa 1 phải 5 giảm).
 * Trả null khi cây không có số định mức (cây ăn trái SOFRI, dừa, mía, rau màu để trống kg/ha).
 */
export function stageNutrientSummary(ref: StageNutrientRef | null): string | null {
  if (!ref) return null;
  const parts = [
    rangeText(ref.nMinKgHa, ref.nMaxKgHa, 'N'),
    rangeText(ref.p2o5MinKgHa, ref.p2o5MaxKgHa, 'P₂O₅'),
    rangeText(ref.k2oMinKgHa, ref.k2oMaxKgHa, 'K₂O'),
  ].filter((x): x is string => x != null);
  if (parts.length === 0) return null;
  const prefix = ref.stageName ? `Giai đoạn ${ref.stageName.toLowerCase()}` : 'Giai đoạn hiện tại';
  return `${prefix} (tham khảo 1 phải 5 giảm): ${parts.join(', ')}.`;
}

/** Kiểm tra form nhập một đợt bón; trả thông báo lỗi tiếng Việt hoặc null nếu hợp lệ */
export function validateScheduleInput(plannedOn: string, fertilizerCode: string, amountText: string): string | null {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(plannedOn.trim())) return 'Chọn ngày bón hợp lệ.';
  if (!fertilizerCode.trim()) return 'Chọn loại phân bón.';
  const amount = Number(amountText.replace(',', '.'));
  if (!Number.isFinite(amount) || amount <= 0 || amount > 100_000) {
    return 'Nhập số kg lớn hơn 0 và không quá 100.000 kg.';
  }
  return null;
}

/** Kiểm tra giá phân người dùng nhập (đồng/kg) */
export function validatePriceInput(priceText: string): string | null {
  const v = Number(priceText.replace(',', '.'));
  if (!Number.isFinite(v) || v <= 0 || v > 10_000_000) {
    return 'Giá phân phải lớn hơn 0 và không quá 10.000.000 đ/kg.';
  }
  return null;
}
