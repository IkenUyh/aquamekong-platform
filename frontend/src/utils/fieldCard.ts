import type { Crop } from '../api/cropApi';
import type { FieldProfile } from '../api/fieldApi';
import { seasonDay } from './cropSchedule';
import { formatDay, formatNumber } from './salinity';

/**
 * Vườn cây lâu năm (cây ăn quả, dừa): giai đoạn duy nhất "Cả năm" của cây trồng. Đếm ngày từ lúc trồng (hàng nghìn
 * ngày) không nói gì với người dùng, và nước ngọt trữ trong mương vườn chứ không phải ao.
 */
export function isOrchard(f: Pick<FieldProfile, 'stage'>, crop: Pick<Crop, 'category'> | undefined): boolean {
  return f.stage?.code === 'ca_nam' && crop?.category === 'CROP';
}

/** Dòng giai đoạn: "Làm đòng – trổ · ngày 41/95", "Gieo ngày 01/12 (còn 8 ngày)", "Cả năm · trồng năm 2018" */
export function stageLine(f: FieldProfile, crop: Crop | undefined, hasBar: boolean): string | null {
  const s = f.stage;
  if (!s) return null;
  if (isOrchard(f, crop)) {
    return f.plantedOn && !s.beforePlanting ? `${s.name} · trồng năm ${f.plantedOn.slice(0, 4)}` : s.name;
  }
  if (s.beforePlanting && f.plantedOn) {
    return `Gieo ngày ${formatDay(f.plantedOn)} (còn ${1 - seasonDay(f.plantedOn)} ngày)`;
  }
  if (s.pastHarvest) return `Đã quá ${f.varietyDays} ngày của giống, cập nhật vụ mới khi gieo lại`;
  if (hasBar && s.day != null && f.varietyDays != null) return `${s.name} · ngày ${s.day}/${f.varietyDays}`;
  return s.day != null ? `${s.name} · ngày ${s.day}` : s.name;
}

/** Chỗ trữ nước ngọt trong câu: "mương vườn" cho vườn cây lâu năm, "ao" cho ruộng khác */
export function pondName(f: Pick<FieldProfile, 'stage'>, crop: Pick<Crop, 'category'> | undefined): string {
  return isOrchard(f, crop) ? 'mương vườn' : 'ao';
}

/** "Mương vườn trữ nước ngọt 800 m³" cho vườn cây lâu năm, "Ao trữ nước ngọt ..." cho ruộng khác */
export function pondLine(f: Pick<FieldProfile, 'stage' | 'pondVolumeM3'>, crop: Crop | undefined): string {
  const volume = f.pondVolumeM3 != null ? ` ${formatNumber(f.pondVolumeM3)} m³` : '';
  return `${isOrchard(f, crop) ? 'Mương vườn' : 'Ao'} trữ nước ngọt${volume}`;
}
