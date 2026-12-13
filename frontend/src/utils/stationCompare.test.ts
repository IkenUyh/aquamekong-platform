import { describe, expect, it } from 'vitest';
import type { Replay, ReplayStation } from '../api/replayApi';
import { compareStations, sideSummary } from './stationCompare';

const station = (id: number, name: string, threshold = 0.5): ReplayStation => ({ id, code: `S${id}`, name, latitude: 10, longitude: 106, threshold });

const replay = (stations: ReplayStation[], rows: Array<(number | null)[]>): Replay => ({
  from: '2024-11-27', to: '2024-12-31', defaultThreshold: 4, stations,
  days: rows.map((salinity, i) => ({
    date: new Date(Date.UTC(2024, 10, 27 + i)).toISOString().slice(0, 10),
    salinity, aboveCount: 0, openCount: 0, warningCount: 0, events: [],
  })),
  earlyWarning: { available: false, seasons: [], opened: 0, warnedAhead: 0, medianLeadDays: null, warnings: 0, hits: 0, misses: 0 },
} as Replay);

const HM = station(4972, 'Hòa Minh - CT - TV');
const PCC = station(42, 'Phà Cổ Chiên - MCN - BT');

describe('compareStations', () => {
  it('says which station crossed the threshold first and how many days later the other did', () => {
    // Hòa Minh vượt ngày thứ 2 (28/11), Phà Cổ Chiên ngày thứ 30 (26/12)
    // Thứ tự trạm trong Replay: Phà Cổ Chiên, một trạm khác, Hòa Minh
    const rows = Array.from({ length: 35 }, (_, i) => [i >= 29 ? 0.8 : 0.2, 9, i >= 1 ? 2 + i / 10 : 0.3]);
    const c = compareStations(replay([PCC, station(1, 'Khác'), HM], rows), 42, 4972)!;
    expect(c.sentence).toBe('Mặn vượt 0,5‰ ở Hòa Minh từ 28/11/2024, ở Phà Cổ Chiên từ 26/12/2024, chậm hơn 28 ngày.');
    expect(c.a.station.id).toBe(42);
    expect(c.b.firstAbove).toBe('2024-11-28');
    expect(c.sharedThreshold).toBe(0.5);
    expect(c.data[0]).toEqual({ i: 0, date: '2024-11-27', a: 0.2, b: 0.3 });
    expect(sideSummary(c.b)).toBe('Cao nhất 5,40‰ ngày 31/12/2024 · 34 ngày trên ngưỡng');
  });

  it('handles a station that never crosses, neither crossing, and the same day', () => {
    const r = replay([HM, PCC], [[0.1, null], [0.9, 0.2], [1, 0.3]]);
    expect(compareStations(r, 4972, 42)!.sentence)
      .toBe('Mặn vượt 0,5‰ ở Hòa Minh từ 28/11/2024, còn Phà Cổ Chiên không vượt trong giai đoạn này.');
    expect(compareStations(replay([HM, PCC], [[0.1, 0.2]]), 4972, 42)!.sentence)
      .toBe('Cả Hòa Minh và Phà Cổ Chiên đều không vượt 0,5‰ trong giai đoạn này.');
    expect(compareStations(replay([HM, PCC], [[0.1, 0.2], [0.6, 0.7]]), 4972, 42)!.sentence)
      .toBe('Mặn vượt 0,5‰ ở Hòa Minh và Phà Cổ Chiên cùng ngày 28/11/2024.');
  });

  it('does not claim a first crossing for a station already above the threshold when the period starts', () => {
    const r = replay([HM, PCC], [[0.9, 0.2], [1, 0.3], [1.2, 0.6]]);
    expect(compareStations(r, 42, 4972)!.sentence).toBe('Hòa Minh đã trên 0,5‰ ngay từ đầu giai đoạn (27/11/2024), '
      + 'Phà Cổ Chiên vượt từ 29/11/2024, chậm hơn ít nhất 2 ngày. Chọn khoảng ngày sớm hơn để thấy ngày vượt đầu tiên.');
    // Trạm A chưa có số đo ngày đầu: "đầu giai đoạn" là số đo đầu tiên của từng trạm
    expect(compareStations(replay([HM, PCC], [[0.7, null], [0.9, 0.6]]), 42, 4972)!.sentence)
      .toBe('Cả Phà Cổ Chiên và Hòa Minh đã trên 0,5‰ ngay từ đầu giai đoạn.');
  });

  it('uses each station threshold and draws no shared line when they differ', () => {
    const c = compareStations(replay([station(1, 'A', 4), station(2, 'B', 2)], [[3, 3]]), 1, 2)!;
    expect(c.sharedThreshold).toBeNull();
    expect(c.sentence).toBe('Mặn vượt ngưỡng ở B từ 27/11/2024, còn A không vượt trong giai đoạn này.');
    expect(sideSummary({ ...c.a, peak: null })).toBe('Không có số đo trong giai đoạn này');
  });

  it('needs two different stations from the replay', () => {
    const r = replay([HM, PCC], [[1, 1]]);
    expect(compareStations(r, 4972, null)).toBeNull();
    expect(compareStations(r, 42, 42)).toBeNull();
    expect(compareStations(r, 42, 999)).toBeNull();
  });
});
