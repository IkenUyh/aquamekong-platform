import type { Replay, ReplayStation } from '../api/replayApi';
import { shortStationName } from './zaloMessage';
import { formatDay, formatNumber, formatSalinity } from './salinity';

/**
 * So hai trạm trong giai đoạn phát lại: độ mặn lớn nhất theo ngày của mỗi trạm (từ Replay.days) và ngày đầu tiên
 * vượt ngưỡng. Dùng để thấy mặn tới trạm gần cửa biển trước rồi mới lên trạm phía trên cùng sông.
 * App không biết hai trạm có cùng sông không: câu so sánh chỉ nói trạm nào vượt trước, bao nhiêu ngày.
 */
export interface CompareSide {
  station: ReplayStation;
  /** Ngày đầu tiên số đo vượt ngưỡng của trạm trong giai đoạn, null = không vượt */
  firstAbove: string | null;
  /** Số đo đầu tiên trong giai đoạn đã vượt: mặn tới từ trước, firstAbove chỉ là ngày đầu giai đoạn */
  aboveAtStart: boolean;
  peak: number | null;
  peakDate: string | null;
  daysAbove: number;
}

export interface StationComparison {
  /** a, b: độ mặn của hai trạm (null = không có số đo) */
  data: { i: number; date: string; a: number | null; b: number | null }[];
  a: CompareSide;
  b: CompareSide;
  /** Cùng ngưỡng (đã chọn cây trồng, hoặc hai trạm cùng ngưỡng rule) thì vẽ một vạch ngưỡng */
  sharedThreshold: number | null;
  /** "Mặn vượt 0,5‰ ở Hòa Minh từ 28/11/2024, ở Phà Cổ Chiên từ 26/12/2024, chậm hơn 28 ngày." */
  sentence: string;
}

const dayMs = 24 * 60 * 60 * 1000;
const daysBetween = (from: string, to: string) => Math.round((Date.parse(to) - Date.parse(from)) / dayMs);
const fullDay = (iso: string) => `${formatDay(iso)}/${iso.slice(0, 4)}`;

function side(replay: Replay, index: number): CompareSide {
  const station = replay.stations[index];
  let firstAbove: string | null = null;
  let peak: number | null = null;
  let peakDate: string | null = null;
  let daysAbove = 0;
  let aboveAtStart = false;
  let seen = false;
  for (const d of replay.days) {
    const v = d.salinity[index];
    if (v == null) continue;
    if (!seen) aboveAtStart = v > station.threshold;
    seen = true;
    if (v > station.threshold) {
      daysAbove++;
      firstAbove ??= d.date;
    }
    if (peak == null || v > peak) {
      peak = v;
      peakDate = d.date;
    }
  }
  return { station, firstAbove, aboveAtStart, peak, peakDate, daysAbove };
}

function sentenceFor(a: CompareSide, b: CompareSide, shared: number | null): string {
  const name = (s: CompareSide) => shortStationName(s.station.name);
  const limit = shared != null ? `${formatNumber(shared)}‰` : 'ngưỡng';
  if (a.firstAbove == null && b.firstAbove == null) {
    return `Cả ${name(a)} và ${name(b)} đều không vượt ${limit} trong giai đoạn này.`;
  }
  if (a.firstAbove == null || b.firstAbove == null) {
    const [hit, miss] = a.firstAbove != null ? [a, b] : [b, a];
    return `Mặn vượt ${limit} ở ${name(hit)} từ ${fullDay(hit.firstAbove!)}, còn ${name(miss)} không vượt trong giai đoạn này.`;
  }
  if (a.aboveAtStart && b.aboveAtStart) {
    return `Cả ${name(a)} và ${name(b)} đã trên ${limit} ngay từ đầu giai đoạn.`;
  }
  const [first, second] = a.firstAbove <= b.firstAbove ? [a, b] : [b, a];
  const gap = daysBetween(first.firstAbove!, second.firstAbove!);
  if (first.aboveAtStart) {
    // Không biết trạm kia vượt từ ngày nào trước giai đoạn: chỉ nói "ít nhất"
    return `${name(first)} đã trên ${limit} ngay từ đầu giai đoạn (${fullDay(first.firstAbove!)}), ${name(second)} vượt từ `
      + `${fullDay(second.firstAbove!)}, chậm hơn ít nhất ${gap} ngày. Chọn khoảng ngày sớm hơn để thấy ngày vượt đầu tiên.`;
  }
  if (gap === 0) return `Mặn vượt ${limit} ở ${name(a)} và ${name(b)} cùng ngày ${fullDay(a.firstAbove)}.`;
  return `Mặn vượt ${limit} ở ${name(first)} từ ${fullDay(first.firstAbove!)}, ở ${name(second)} từ `
    + `${fullDay(second.firstAbove!)}, chậm hơn ${gap} ngày.`;
}

/** null khi thiếu trạm, chọn trùng trạm hoặc trạm không có trong giai đoạn */
export function compareStations(replay: Replay, idA: number | null, idB: number | null): StationComparison | null {
  if (idA == null || idB == null || idA === idB) return null;
  const ia = replay.stations.findIndex((s) => s.id === idA);
  const ib = replay.stations.findIndex((s) => s.id === idB);
  if (ia < 0 || ib < 0) return null;
  const a = side(replay, ia);
  const b = side(replay, ib);
  const sharedThreshold = a.station.threshold === b.station.threshold ? a.station.threshold : null;
  return {
    data: replay.days.map((d, i) => ({ i, date: d.date, a: d.salinity[ia], b: d.salinity[ib] })),
    a,
    b,
    sharedThreshold,
    sentence: sentenceFor(a, b, sharedThreshold),
  };
}

/** "Cao nhất 13,09‰ ngày 10/04/2025 · 179 ngày trên ngưỡng" */
export function sideSummary(s: CompareSide): string {
  if (s.peak == null) return 'Không có số đo trong giai đoạn này';
  return `Cao nhất ${formatSalinity(s.peak)}‰ ngày ${fullDay(s.peakDate!)} · ${s.daysAbove} ngày trên ngưỡng`;
}
