import { describe, expect, it } from 'vitest';
import type { VerificationPoint } from '../api/accuracyApi';
import { holdsLatestReading, modelName, storedSeries } from './storedForecast';

const pt = (forecastDate: string, leadDays: number, predicted: number, actual: number,
  modelVersion = 'stgnn-daily-v2+gb-risk-v2'): VerificationPoint => ({
  forecastDate, issuedOn: forecastDate, leadDays, predicted, actual, modelVersion,
});

describe('storedSeries', () => {
  // Số đo: 10/12 = 1, 11/12 = 2, 12/12 = 4, 13/12 = 3
  const points = [
    pt('2026-12-10', 1, 1.1, 1),
    pt('2026-12-11', 1, 1.5, 2),
    pt('2026-12-12', 1, 3.5, 4), pt('2026-12-12', 2, 3, 4),
    pt('2026-12-13', 1, 3.6, 3), pt('2026-12-13', 2, 3.2, 3),
  ];

  it('puts the stored AI forecast at one lead next to every measured day', () => {
    const s = storedSeries(points, 2);
    expect(s.data).toEqual([
      { date: '2026-12-10', actual: 1, predicted: null, rerun: null },
      { date: '2026-12-11', actual: 2, predicted: null, rerun: null },
      { date: '2026-12-12', actual: 4, predicted: 3, rerun: null },
      { date: '2026-12-13', actual: 3, predicted: 3.2, rerun: null },
    ]);
    expect(s.count).toBe(2);
    expect(s.since).toBe('2026-12-12');
    expect(s.model).toBe('stgnn-daily-v2+gb-risk-v2');
  });

  it('scores the AI and "keep the reading N days earlier" on the same days', () => {
    // Trước 2 ngày: 12/12 AI lệch 1, giữ nguyên (10/12 = 1) lệch 3; 13/12 AI lệch 0,2, giữ nguyên (11/12 = 2) lệch 1
    const s = storedSeries(points, 2);
    expect(s.compared).toBe(2);
    expect(s.aiMae).toBeCloseTo(0.6);
    expect(s.persistenceMae).toBeCloseTo(2);
    // Trước 1 ngày: 10/12 không có số đo 09/12 nên không tính
    const one = storedSeries(points, 1);
    expect(one.count).toBe(4);
    expect(one.compared).toBe(3);
  });

  it('has no scores without stored forecasts at that lead', () => {
    const s = storedSeries(points, 5);
    expect(s).toMatchObject({ count: 0, compared: 0, aiMae: null, persistenceMae: null, since: null, model: null });
  });
});

describe('storedSeries with a rerun', () => {
  it('fills only the days without a stored forecast and scores them apart', () => {
    const stored = [pt('2026-12-12', 1, 3.5, 4)];
    const rerun = [
      pt('2026-12-10', 1, 0.9, 1, 'gb-risk-v2'),
      pt('2026-12-11', 1, 1, 2, 'gb-risk-v2'),
      pt('2026-12-12', 1, 2, 4, 'gb-risk-v2'),            // có dự báo đã lưu: bỏ
      pt('2026-12-11', 3, 1, 2, 'gb-risk-v2'),            // mốc khác
    ];
    const s = storedSeries(stored, 1, rerun);
    expect(s.data.map((d) => [d.date, d.predicted, d.rerun])).toEqual([
      ['2026-12-10', null, 0.9], ['2026-12-11', null, 1], ['2026-12-12', 3.5, null],
    ]);
    expect(s.count).toBe(1);
    expect(s.aiMae).toBeCloseTo(0.5);                    // 12/12: lệch 0,5, giữ nguyên (11/12 = 2) lệch 2
    expect(s.persistenceMae).toBeCloseTo(2);
    expect(s.rerunCount).toBe(2);
    expect(s.rerunCompared).toBe(1);                     // 10/12 không có số đo 09/12
    expect(s.rerunMae).toBeCloseTo(1);                   // 11/12: lệch 1, giữ nguyên (10/12 = 1) lệch 1
    expect(s.rerunPersistenceMae).toBeCloseTo(1);
  });
});

describe('model wording', () => {
  it('names the models and flags leads where the risk model holds the latest reading', () => {
    expect(modelName('stgnn-daily-v2+gb-risk-v2')).toBe('ST-GNN + mô hình rủi ro');
    expect(modelName('gb-risk-v2')).toBe('mô hình rủi ro');
    expect(holdsLatestReading('gb-risk-v2', 3)).toContain('giữ số đo mới nhất');
    expect(holdsLatestReading('gb-risk-v2', 4)).toBeNull();
    expect(holdsLatestReading('stgnn-daily-v2+gb-risk-v2', 1)).toBeNull();
  });
});
