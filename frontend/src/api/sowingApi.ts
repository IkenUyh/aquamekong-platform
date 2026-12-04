import apiClient from './client';

/** Một ngày gieo thử trên từng năm lịch sử (backend SowingCalendar). Ngày là YYYY-MM-DD của vụ sắp tới. */
export interface SowingCandidate {
  sowOn: string;
  /** Giai đoạn nhạy mặn nhất (lúa: làm đòng – trổ) */
  sensitiveFrom: string;
  sensitiveTo: string;
  harvestOn: string;
  yearsEvaluated: number;
  /** Số năm có ngày trong giai đoạn nhạy mặn hơn ngưỡng của giai đoạn đó */
  yearsExceeded: number;
  /** % năng suất có thể giảm (FAO 29), trung vị qua các năm; null khi cây không có số FAO */
  medianLossPercent: number | null;
  worstLossPercent: number | null;
  /** Độ mặn cao nhất trong giai đoạn nhạy qua mọi năm (‰) */
  maxSalinity: number | null;
}

/** Khoảng ngày gieo liền nhau; số năm/% là của ngày gieo xấu nhất trong khoảng */
export interface SowingWindow {
  from: string;
  to: string;
  yearsExceeded: number;
  yearsEvaluated: number;
  medianLossPercent: number | null;
}

/**
 * SUGGEST: có khoảng nên gieo; NO_SAFE_DATE: ngày nào trổ cũng gặp mặn mọi năm; NONE_EXCEEDED: chưa năm nào vượt
 * ngưỡng; INSUFFICIENT_DATA: dưới 3 mùa khô đủ số đo
 */
export type SowingStatus = 'SUGGEST' | 'NO_SAFE_DATE' | 'NONE_EXCEEDED' | 'INSUFFICIENT_DATA';

export interface SowingCalendar {
  status: SowingStatus;
  stationId: number;
  stationName: string;
  cropCode: string;
  varietyDays: number;
  sensitiveStage: string;
  /** Ngưỡng (‰) của giai đoạn nhạy */
  sensitiveThreshold: number | null;
  /** Mùa khô đủ số đo, ghi bằng năm kết thúc mùa (2022 = 12/2021 – 5/2022) */
  seasons: number[];
  /** 01/09 → 28/02, cách 5 ngày; rỗng khi INSUFFICIENT_DATA */
  candidates: SowingCandidate[];
  sow: SowingWindow[];
  avoid: SowingWindow | null;
}

/** Trung vị và P90 độ mặn cao nhất trong ngày của một tuần, qua các năm */
export interface WeekStat {
  week: number;
  /** Ngày đầu tuần (năm không nhuận; chỉ dùng ngày/tháng) */
  from: string;
  median: number;
  p90: number;
  years: number;
}

export interface SalinityClimatology {
  stationId: number;
  stationName: string;
  weeks: WeekStat[];
  seasonsAvailable: number;
  seasons: number[];
  firstDate: string | null;
  lastDate: string | null;
}

export interface SowingQuery {
  stationId: number;
  cropCode: string;
  varietyDays: number;
}

export const sowingApi = {
  /** null (204) khi cây không chia giai đoạn */
  calendar: (q: SowingQuery) => apiClient.get<SowingCalendar | ''>('/sowing-calendar', { params: q })
    .then((r) => (r.status === 204 || !r.data ? null : r.data)),
  /** null (204) khi ruộng không có trạm, không phải lúa, hoặc thiếu số ngày giống */
  forField: (id: number) => apiClient.get<SowingCalendar | ''>(`/fields/${id}/sowing-calendar`)
    .then((r) => (r.status === 204 || !r.data ? null : r.data)),
  climatology: (stationId: number) => apiClient.get<SalinityClimatology>(`/stations/${stationId}/salinity-climatology`)
    .then((r) => r.data),
};
