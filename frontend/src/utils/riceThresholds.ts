import { formatNumber, SALINITY_CLASS_LABELS, type SalinityClass } from './salinity';

/**
 * Ngưỡng lúa của vùng nguyên liệu: mức cảnh báo (vàng) và mức nguy hiểm (đỏ), tạm đặt 2‰ và 4‰. Ngưỡng chính xác cho
 * lúa của từng vùng chưa có nguồn, nên người dùng sửa được theo khuyến cáo địa phương; giữ trên máy (localStorage),
 * trình duyệt chặn lưu trữ thì giữ trong bộ nhớ.
 */
export interface RiceThresholds {
  warn: number;
  danger: number;
}

export const DEFAULT_RICE_THRESHOLDS: RiceThresholds = { warn: 2, danger: 4 };
export const RICE_THRESHOLDS_KEY = 'aquamekong.riceThresholds';
/** Mức cao nhất nhập được (‰): trên mức này không còn là ngưỡng cho lúa */
export const RICE_THRESHOLD_MAX = 20;

let memory: string | null = null;

export function validRiceThresholds(t: RiceThresholds): boolean {
  return Number.isFinite(t.warn) && Number.isFinite(t.danger) && t.warn > 0 && t.warn < t.danger
    && t.danger <= RICE_THRESHOLD_MAX;
}

export function parseRiceThresholds(raw: string | null): RiceThresholds {
  if (!raw) return DEFAULT_RICE_THRESHOLDS;
  try {
    const v = JSON.parse(raw) as Partial<RiceThresholds>;
    const t = { warn: Number(v.warn), danger: Number(v.danger) };
    return validRiceThresholds(t) ? t : DEFAULT_RICE_THRESHOLDS;
  } catch {
    return DEFAULT_RICE_THRESHOLDS;
  }
}

export function loadRiceThresholds(): RiceThresholds {
  let raw: string | null = null;
  try {
    raw = globalThis.localStorage?.getItem(RICE_THRESHOLDS_KEY) ?? null;
  } catch {
    // Bị chặn: dùng bản trong bộ nhớ
  }
  return parseRiceThresholds(raw ?? memory);
}

export function saveRiceThresholds(t: RiceThresholds): void {
  if (!validRiceThresholds(t)) return;
  memory = JSON.stringify(t);
  try {
    globalThis.localStorage?.setItem(RICE_THRESHOLDS_KEY, memory);
  } catch {
    // Bị chặn: chỉ giữ trong bộ nhớ
  }
}

/** Ba mức theo ngưỡng vùng: trên mức đỏ HIGH, trên mức vàng MEDIUM, còn lại LOW */
export function classifyWithWarning(value: number | null | undefined, warn: number, danger: number): SalinityClass {
  if (value == null) return 'UNKNOWN';
  if (value > danger) return 'HIGH';
  if (value > warn) return 'MEDIUM';
  return 'LOW';
}

/** Chú giải cho classifyWithWarning, theo thứ tự hiện trên bản đồ */
export function warningLegend(warn: number, danger: number): { cls: SalinityClass; label: string }[] {
  return [
    { cls: 'HIGH', label: `Nguy hiểm (> ${formatNumber(danger)}‰)` },
    { cls: 'MEDIUM', label: `Cảnh báo (${formatNumber(warn)} – ${formatNumber(danger)}‰)` },
    { cls: 'LOW', label: `An toàn (≤ ${formatNumber(warn)}‰)` },
    { cls: 'UNKNOWN', label: SALINITY_CLASS_LABELS.UNKNOWN },
  ];
}
