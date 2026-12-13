import type { VerificationPoint } from '../api/accuracyApi';

/**
 * Dự báo AI đã lưu của một trạm (GET /forecasts/station/{id}/verification) ở một mốc "trước N ngày", đặt cạnh số đo
 * thật, và so với mốc "giữ nguyên số đo": dự báo ngày D = số đo ngày D − N. Hai sai số tính trên cùng các ngày.
 * Khác backtest (/forecasts/accuracy, chạy lại mô hình giữ nguyên): đây là dự báo app đã thật sự đưa ra mỗi sáng.
 */
export interface StoredSeries {
  /**
   * Mọi ngày có số đo trong kết quả, tăng dần; predicted = null khi ngày đó không có dự báo đã lưu ở mốc này; rerun =
   * dự báo chạy lại, chỉ ở những ngày không có dự báo đã lưu
   */
  data: { date: string; actual: number; predicted: number | null; rerun: number | null }[];
  /** Số dự báo ở mốc này đã có số thật */
  count: number;
  /** Số ngày tính được cả hai sai số (có số đo ngày D − N) */
  compared: number;
  aiMae: number | null;
  persistenceMae: number | null;
  /** Ngày dự báo đầu tiên ở mốc này */
  since: string | null;
  /** Model của dự báo mới nhất ở mốc này */
  model: string | null;
  /** Số ngày chỉ có dự báo chạy lại ở mốc này, và sai số của chúng so với giữ nguyên trên cùng các ngày */
  rerunCount: number;
  rerunCompared: number;
  rerunMae: number | null;
  rerunPersistenceMae: number | null;
}

const minusDays = (iso: string, n: number) => {
  const d = new Date(`${iso}T00:00:00Z`);
  d.setUTCDate(d.getUTCDate() - n);
  return d.toISOString().slice(0, 10);
};

function scoreAgainstPersistence(points: VerificationPoint[], lead: number, actualByDate: Map<string, number>) {
  let aiSum = 0;
  let persistenceSum = 0;
  let compared = 0;
  for (const p of points) {
    const before = actualByDate.get(minusDays(p.forecastDate, lead));
    if (before == null) continue;
    aiSum += Math.abs(p.predicted - p.actual);
    persistenceSum += Math.abs(before - p.actual);
    compared++;
  }
  return {
    compared,
    mae: compared > 0 ? aiSum / compared : null,
    persistenceMae: compared > 0 ? persistenceSum / compared : null,
  };
}

/**
 * rerun: dự báo chạy lại (GET /forecasts/station/{id}/rerun); chỉ dùng ở những ngày không có dự báo đã lưu ở mốc này,
 * chấm riêng, không gộp vào sai số của dự báo đã lưu.
 */
export function storedSeries(points: VerificationPoint[], lead: number, rerun: VerificationPoint[] = []): StoredSeries {
  const actualByDate = new Map<string, number>();
  for (const p of [...rerun, ...points]) actualByDate.set(p.forecastDate, p.actual);
  const byDate = (list: VerificationPoint[]) =>
    list.filter((p) => p.leadDays === lead).sort((a, b) => a.forecastDate.localeCompare(b.forecastDate));
  const atLead = byDate(points);
  const predictedByDate = new Map(atLead.map((p) => [p.forecastDate, p.predicted]));
  const rerunAtLead = byDate(rerun).filter((p) => !predictedByDate.has(p.forecastDate));
  const rerunByDate = new Map(rerunAtLead.map((p) => [p.forecastDate, p.predicted]));

  const stored = scoreAgainstPersistence(atLead, lead, actualByDate);
  const rerunScore = scoreAgainstPersistence(rerunAtLead, lead, actualByDate);
  const data = [...actualByDate.entries()]
    .sort(([a], [b]) => a.localeCompare(b))
    .map(([date, actual]) => ({
      date, actual, predicted: predictedByDate.get(date) ?? null, rerun: rerunByDate.get(date) ?? null,
    }));
  return {
    data,
    count: atLead.length,
    compared: stored.compared,
    aiMae: stored.mae,
    persistenceMae: stored.persistenceMae,
    since: atLead[0]?.forecastDate ?? null,
    model: atLead[atLead.length - 1]?.modelVersion ?? null,
    rerunCount: rerunAtLead.length,
    rerunCompared: rerunScore.compared,
    rerunMae: rerunScore.mae,
    rerunPersistenceMae: rerunScore.persistenceMae,
  };
}

/** Tên mô hình cho người xem: "stgnn-daily-v2+gb-risk-v2" -> "ST-GNN + mô hình rủi ro" */
export function modelName(version: string | null): string {
  if (!version) return 'mô hình';
  if (version.startsWith('stgnn')) return version.includes('gb-risk') ? 'ST-GNN + mô hình rủi ro' : 'ST-GNN';
  if (version.startsWith('gb-risk')) return 'mô hình rủi ro';
  if (version.startsWith('statistical')) return 'giữ nguyên số đo';
  return version;
}

/**
 * Mô hình rủi ro chỉ dự báo độ mặn từ ngày 4 (trạm đủ 2 năm số đo); ngày 1–3 nó giữ số đo mới nhất. Trả về câu
 * giải thích khi đường dự báo ở mốc này thực chất là số đo cũ dời ngày, null khi không phải.
 */
export function holdsLatestReading(model: string | null, lead: number): string | null {
  if (model?.startsWith('gb-risk') && lead <= 3) {
    return 'Trạm này chỉ có mô hình rủi ro: dự báo 1–3 ngày tới giữ số đo mới nhất, mô hình tính từ ngày thứ 4.';
  }
  return null;
}
