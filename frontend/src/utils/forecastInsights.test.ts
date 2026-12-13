import { describe, expect, it } from 'vitest';
import type { SalinityForecast } from '../types';
import { buildInsights, type InsightStation } from './forecastInsights';

const DAYS = ['2026-12-14', '2026-12-15', '2026-12-16', '2026-12-17'];
const LIMIT = { value: 4, label: 'ngưỡng 4‰' };

function station(name: string, values: number[], risk: (number | null)[] = [], modelVersion = 'gb-risk-v2'): InsightStation {
  return {
    name,
    forecasts: values.map((v, k): SalinityForecast => ({
      id: k, stationId: 1, forecastDate: DAYS[k], predictedSalinity: v, riskSalinity: risk[k] ?? null, modelVersion,
    })),
  };
}

describe('buildInsights', () => {
  it('names the saltiest stations already above the threshold, short names, and counts the rest', () => {
    const items = [
      station('Kênh Lô 8 - BL', [18.09, 18, 18, 18]),
      station('Cầu Chiên Túp 1 - BL', [24.88, 24, 24, 24]),
      station('Kênh Trường Sơn - BL', [20.55, 20, 20, 20]),
      station('Cầu Chiên Túp 2 - BL', [19.97, 19, 19, 19]),
      station('KCVH - Kim Quy', [4.63, 4.63, 4.63, 4.63]),
      station('Phà Cổ Chiên - MCN - BT', [0.1, 0.1, 0.1, 0.1]),
    ];
    expect(buildInsights(items, LIMIT)).toEqual([
      '5 trạm đang mặn hơn ngưỡng 4‰, mặn nhất: Cầu Chiên Túp 1 (24,9‰), Kênh Trường Sơn (20,6‰), Cầu Chiên Túp 2 (20‰) '
        + 'và 2 trạm khác. Không lấy nước sông ở các nơi này.',
    ]);
  });

  it('puts stations that cross later and stations that may cross in their own sentences, earliest first', () => {
    const items = [
      station('Vàm Trà Vinh - TV', [3, 3.5, 4.2, 5]),
      station('GSMT - Vĩnh Thuận', [2, 2, 2, 2], [3, 3, 6.7, 6]),
      station('Âu Thuyền - HL - Xẻo Rô', [2, 2, 2, 2], [3, 4.5, 5, 5]),
      station('Cái Lớn', [1, 1, 1, 1], [1, 1, 1, 1]),
    ];
    expect(buildInsights(items, LIMIT)).toEqual([
      'Sắp mặn hơn ngưỡng 4‰: Vàm Trà Vinh từ 16/12. Lấy nước trước các ngày đó.',
      'Có thể mặn hơn ngưỡng 4‰, nên trữ sẵn nước ngọt: Âu Thuyền - HL - Xẻo Rô từ 15/12, GSMT - Vĩnh Thuận từ 16/12.',
    ]);
  });

  it('says the week looks safe when nothing crosses, and skips stations without a forecast', () => {
    expect(buildInsights([station('Phà Cổ Chiên - MCN - BT', [0.1, 0.1]), station('Mất tín hiệu', [])], LIMIT))
      .toEqual(['Tuần này chưa thấy trạm nào mặn hơn ngưỡng 4‰.']);
    expect(buildInsights([station('Mất tín hiệu', [])], LIMIT)).toEqual([]);
  });

  it('flags simulated forecasts', () => {
    expect(buildInsights([station('Trạm thử - X', [1, 1], [], 'simulated-v1')], LIMIT)).toEqual([
      'Tuần này chưa thấy trạm nào mặn hơn ngưỡng 4‰.',
      'Trạm thử chưa đủ số đo, số dự báo chỉ là mô phỏng.',
    ]);
  });
});
