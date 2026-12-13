import type { SalinityForecast } from '../types';
import { formatDay, formatNumber } from './salinity';
import { shortStationName } from './zaloMessage';

/**
 * "Nhận xét chung" của trang Dự báo, viết cho nông dân: vài câu ngắn, tên trạm rút gọn, mỗi nhóm chỉ kể vài trạm
 * (đủ cả danh sách ở bảng ngay dưới). Ba nhóm: đang mặn hơn ngưỡng (từ ngày dự báo đầu tiên), sắp vượt (từ một ngày
 * sau), và có thể vượt theo mức "có thể lên tới" của mô hình rủi ro (nên trữ nước ngọt trước).
 */
export interface InsightStation {
  name: string;
  forecasts: SalinityForecast[];
}

/** Ngưỡng đang so; label như "ngưỡng 4‰" hay "ngưỡng sầu riêng 0,5‰" */
export interface InsightLimit {
  value: number;
  label: string;
}

/** Số trạm kể tên trong mỗi câu; còn lại gộp thành "và N trạm khác" */
export const NAMED_STATIONS = 3;

const salinity = (v: number) => `${formatNumber(Math.round(v * 10) / 10)}‰`;

function listNames(parts: string[]): string {
  const shown = parts.slice(0, NAMED_STATIONS);
  const rest = parts.length - shown.length;
  return rest > 0 ? `${shown.join(', ')} và ${rest} trạm khác` : shown.join(', ');
}

export function buildInsights(items: InsightStation[], limit: InsightLimit): string[] {
  const ready = items
    .map((i) => ({ ...i, forecasts: [...i.forecasts].sort((a, b) => a.forecastDate.localeCompare(b.forecastDate)) }))
    .filter((i) => i.forecasts.length > 0);
  if (ready.length === 0) return [];

  const name = (i: InsightStation) => shortStationName(i.name);
  const exceeding = ready
    .map((i) => {
      const above = i.forecasts.filter((f) => f.predictedSalinity > limit.value);
      return { i, first: above[0], peak: Math.max(...above.map((f) => f.predictedSalinity)) };
    })
    .filter((x) => x.first);
  const now = exceeding
    .filter((x) => x.first.forecastDate === x.i.forecasts[0].forecastDate)
    .sort((a, b) => b.peak - a.peak);
  const soon = exceeding
    .filter((x) => x.first.forecastDate !== x.i.forecasts[0].forecastDate)
    .sort((a, b) => a.first.forecastDate.localeCompare(b.first.forecastDate));

  const exceedingIds = new Set(exceeding.map((x) => x.i));
  const atRisk = ready
    .filter((i) => !exceedingIds.has(i))
    .map((i) => ({ i, first: i.forecasts.find((f) => (f.riskSalinity ?? 0) > limit.value) }))
    .filter((x) => x.first)
    .sort((a, b) => a.first!.forecastDate.localeCompare(b.first!.forecastDate));

  const insights: string[] = [];
  if (now.length > 0) {
    insights.push(`${now.length} trạm đang mặn hơn ${limit.label}, mặn nhất: `
      + `${listNames(now.map((x) => `${name(x.i)} (${salinity(x.peak)})`))}. Không lấy nước sông ở các nơi này.`);
  }
  if (soon.length > 0) {
    insights.push(`Sắp mặn hơn ${limit.label}: `
      + `${listNames(soon.map((x) => `${name(x.i)} từ ${formatDay(x.first.forecastDate)}`))}. Lấy nước trước các ngày đó.`);
  }
  if (atRisk.length > 0) {
    insights.push(`Có thể mặn hơn ${limit.label}, nên trữ sẵn nước ngọt: `
      + `${listNames(atRisk.map((x) => `${name(x.i)} từ ${formatDay(x.first!.forecastDate)}`))}.`);
  }
  if (insights.length === 0) {
    insights.push(`Tuần này chưa thấy trạm nào mặn hơn ${limit.label}.`);
  }

  const simulated = ready.filter((i) => i.forecasts[0].modelVersion?.startsWith('simulated'));
  if (simulated.length > 0) {
    insights.push(`${listNames(simulated.map(name))} chưa đủ số đo, số dự báo chỉ là mô phỏng.`);
  }
  return insights;
}
