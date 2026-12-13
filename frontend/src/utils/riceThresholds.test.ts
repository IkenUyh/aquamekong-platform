import { beforeEach, describe, expect, it, vi } from 'vitest';
import {
  classifyWithWarning, DEFAULT_RICE_THRESHOLDS, loadRiceThresholds, parseRiceThresholds, RICE_THRESHOLDS_KEY,
  saveRiceThresholds, warningLegend,
} from './riceThresholds';

/** localStorage giả trong môi trường node của vitest */
function fakeStorage(): Storage {
  const data = new Map<string, string>();
  return {
    get length() { return data.size; },
    clear: () => data.clear(),
    getItem: (k: string) => data.get(k) ?? null,
    key: (i: number) => [...data.keys()][i] ?? null,
    removeItem: (k: string) => { data.delete(k); },
    setItem: (k: string, v: string) => { data.set(k, v); },
  };
}

describe('rice thresholds', () => {
  beforeEach(() => vi.stubGlobal('localStorage', fakeStorage()));

  it('defaults to 2‰ warning and 4‰ danger', () => {
    expect(loadRiceThresholds()).toEqual({ warn: 2, danger: 4 });
  });

  it('keeps what the region set, and ignores values that make no sense', () => {
    saveRiceThresholds({ warn: 1.5, danger: 3 });
    expect(loadRiceThresholds()).toEqual({ warn: 1.5, danger: 3 });
    saveRiceThresholds({ warn: 3, danger: 2 });
    expect(loadRiceThresholds()).toEqual({ warn: 1.5, danger: 3 });
    expect(parseRiceThresholds('{"warn":0,"danger":4}')).toEqual(DEFAULT_RICE_THRESHOLDS);
    expect(parseRiceThresholds('{"warn":2,"danger":50}')).toEqual(DEFAULT_RICE_THRESHOLDS);
    expect(parseRiceThresholds('không phải JSON')).toEqual(DEFAULT_RICE_THRESHOLDS);
    localStorage.setItem(RICE_THRESHOLDS_KEY, '{"warn":"2,5"}');
    expect(loadRiceThresholds()).toEqual(DEFAULT_RICE_THRESHOLDS);
  });

  it('classifies into three levels at the region thresholds', () => {
    expect([0.5, 2, 2.01, 4, 4.01, null].map((v) => classifyWithWarning(v, 2, 4)))
      .toEqual(['LOW', 'LOW', 'MEDIUM', 'MEDIUM', 'HIGH', 'UNKNOWN']);
    expect(warningLegend(2, 4).map((l) => l.label)).toEqual([
      'Nguy hiểm (> 4‰)', 'Cảnh báo (2 – 4‰)', 'An toàn (≤ 2‰)', 'Chưa có dữ liệu',
    ]);
  });
});
