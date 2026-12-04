import type { SowingCalendar, SowingCandidate, SowingWindow, WeekStat } from '../api/sowingApi';
import { formatDay, formatNumber } from './salinity';

/** Như backend SowingCalendar.MIN_YEARS: ngày gieo tính được dưới ngần này năm thì không đánh giá */
export const MIN_YEARS = 3;

export type SowingLevel = 'GOOD' | 'SOME' | 'BAD' | 'UNKNOWN';

/** GOOD: chưa năm nào trổ gặp mặn; SOME: dưới nửa số năm; BAD: từ nửa trở lên; UNKNOWN: chưa đủ năm */
export function candidateLevel(c: SowingCandidate): SowingLevel {
  if (c.yearsEvaluated < MIN_YEARS) return 'UNKNOWN';
  if (c.yearsExceeded === 0) return 'GOOD';
  return c.yearsExceeded * 2 < c.yearsEvaluated ? 'SOME' : 'BAD';
}

export const LEVEL_CLASS: Record<SowingLevel, string> = {
  GOOD: 'bg-green-500',
  SOME: 'bg-yellow-400',
  BAD: 'bg-red-600',
  UNKNOWN: 'bg-gray-200',
};

export const LEVEL_LABEL: Record<SowingLevel, string> = {
  GOOD: 'Chưa năm nào trổ gặp mặn',
  SOME: 'Dưới nửa số năm gặp mặn',
  BAD: 'Nửa số năm trở lên gặp mặn',
  UNKNOWN: 'Chưa đủ số đo',
};

const DAY_MS = 86_400_000;

/**
 * Ngày thứ mấy kể từ 01/09 của vụ (01/09 = 0, 28/02 = 180), tính trên năm không nhuận (29/02 như 28/02) giống backend;
 * null khi ngoài khung 01/09 – 28/02 app thử.
 */
export function seasonOffset(isoDate: string): number | null {
  const [, m, d] = isoDate.split('-').map(Number);
  if (m >= 3 && m <= 8) return null;
  const day = m === 2 ? Math.min(d, 28) : d;
  const date = m >= 9 ? Date.UTC(2001, m - 1, day) : Date.UTC(2002, m - 1, day);
  return Math.round((date - Date.UTC(2001, 8, 1)) / DAY_MS);
}

/** Ngày gieo thử gần ngày đã chọn nhất (cách nhau 5 ngày nên lệch tối đa 2 ngày); null khi ngoài khung */
export function candidateFor(cal: SowingCalendar, isoDate: string): SowingCandidate | null {
  const offset = seasonOffset(isoDate);
  if (offset == null) return null;
  let best: SowingCandidate | null = null;
  let bestGap = Infinity;
  for (const c of cal.candidates) {
    const gap = Math.abs((seasonOffset(c.sowOn) ?? Infinity) - offset);
    if (gap < bestGap) {
      best = c;
      bestGap = gap;
    }
  }
  return bestGap <= 2 ? best : null;
}

const range = (from: string, to: string) => (from === to ? formatDay(from) : `${formatDay(from)} – ${formatDay(to)}`);

/** "Gieo ngày này: trổ khoảng 05/01 – 08/02, 2/5 năm gặp mặn trên 4‰, năng suất có thể giảm khoảng 10%" */
export function pickedText(c: SowingCandidate, threshold: number | null): string {
  const head = `Gieo ngày này: trổ khoảng ${range(c.sensitiveFrom, c.sensitiveTo)}`;
  const harvest = ` Thu hoạch khoảng ${formatDay(c.harvestOn)}.`;
  if (c.yearsEvaluated < MIN_YEARS) return `${head}, chưa đủ năm có số đo để đánh giá.${harvest}`;
  const limit = threshold == null ? '' : ` trên ${formatNumber(threshold)}‰`;
  const salt = c.yearsExceeded === 0
    ? `${c.yearsEvaluated} năm qua chưa gặp mặn${limit}`
    : `${c.yearsExceeded}/${c.yearsEvaluated} năm gặp mặn${limit}`;
  const loss = c.medianLossPercent ? `, năng suất có thể giảm khoảng ${c.medianLossPercent}%` : '';
  return `${head}, ${salt}${loss}.${harvest}`;
}

/** "5 mùa khô 2022–2026" */
export function seasonsText(seasons: number[]): string {
  if (seasons.length === 0) return '0 mùa khô';
  const first = seasons[0];
  const last = seasons[seasons.length - 1];
  return `${seasons.length} mùa khô ${first === last ? first : `${first}–${last}`}`;
}

export function basisText(cal: SowingCalendar): string {
  return `Dựa trên ${seasonsText(cal.seasons)} ở trạm ${cal.stationName}; lịch xuống giống của Sở NN&PTNT địa phương được ưu tiên.`;
}

const windowYears = (w: SowingWindow) => `${w.yearsExceeded}/${w.yearsEvaluated} năm trổ gặp mặn`;

/** Câu gợi ý theo trạng thái: khoảng nên gieo, khoảng nên tránh, hoặc vì sao không gợi ý */
export function suggestionLines(cal: SowingCalendar): string[] {
  switch (cal.status) {
    case 'SUGGEST': {
      const lines = [`Nên gieo: ${cal.sow.map((w) => range(w.from, w.to)).join('; ')}.`];
      if (cal.avoid) lines.push(`Nên tránh: ${range(cal.avoid.from, cal.avoid.to)} (${windowYears(cal.avoid)}).`);
      return lines;
    }
    case 'NO_SAFE_DATE':
      return ['Không có ngày gieo né được mặn trong mùa khô ở trạm này.'];
    case 'NONE_EXCEEDED':
      return [`${cal.seasons.length} năm qua chưa vượt ngưỡng, gieo theo lịch thời vụ của địa phương.`];
    case 'INSUFFICIENT_DATA':
      return [`Trạm này mới có ${seasonsText(cal.seasons)} đủ số đo, cần ít nhất ${MIN_YEARS} mùa để gợi ý ngày gieo.`];
  }
}

/** Tuần chứa 01/09 (cùng cách chia tuần với backend SalinityClimatology) */
const SEPTEMBER_WEEK = 35;

/** Xếp tuần bắt đầu từ tháng 9 để mùa khô nằm giữa biểu đồ */
export function seasonWeeks(weeks: WeekStat[]): Array<WeekStat & { label: string }> {
  return [...weeks]
    .sort((a, b) => ((a.week - SEPTEMBER_WEEK + 52) % 52) - ((b.week - SEPTEMBER_WEEK + 52) % 52))
    .map((w) => ({ ...w, label: formatDay(w.from) }));
}
