import { describe, expect, it } from 'vitest';
import type { BulletinDay, BulletinDto, BulletinRow, BulletinStation } from '../api/bulletinApi';
import type { WaterDayStatus } from '../api/fieldApi';
import { shortStationName, zaloMessage } from './zaloMessage';

const DATES = ['2025-01-10', '2025-01-11', '2025-01-12', '2025-01-13'];
const days = (...statuses: WaterDayStatus[]): BulletinDay[] => statuses.map((status, i) => ({
  date: DATES[i], status, salinity: null, riskSalinity: null, threshold: 0.5, minThreshold: null,
}));
const row = (over: Partial<BulletinRow>): BulletinRow => ({
  cropLabel: 'Sầu riêng', stageName: 'Cả năm', fieldName: null, aquaculture: false, threshold: 0.5, minThreshold: null,
  verdict: 'GREEN', headline: '', safeDaysText: null, fillBy: null, waterNotes: [], delayFertilizer: false,
  fertilizerNotes: [], days: days('SAFE', 'SAFE', 'SAFE', 'SAFE'), ...over,
});
const station = (name: string, rows: BulletinRow[], reporting = true): BulletinStation => ({
  stationId: 1, stationName: name, province: 'Vĩnh Long', latestSalinity: 0.2, latestMeasuredAt: null, reporting,
  verdict: 'GREEN', rows,
});
const bulletin = (stations: BulletinStation[]): BulletinDto => ({
  title: 'Bản tin', generatedAt: '2025-01-10T08:00:00Z', fromDate: '2025-01-10', untilDate: '2025-01-13',
  showFieldNames: false, hasFertilizerAdvice: false,
  summary: { overallVerdict: 'GREEN', stationCount: stations.length, rowCount: 0, attentionCount: 0, delayFertilizerCount: 0, attentionCrops: [] },
  stations,
});

describe('zaloMessage', () => {
  it('puts the sender first and tells when to store fresh water before salinity crosses the crop threshold', () => {
    const text = zaloMessage(bulletin([
      station('Phà Cổ Chiên - MCN - BT', [row({ verdict: 'YELLOW', fillBy: '2025-01-11', days: days('SAFE', 'SAFE', 'EXCEED', 'EXCEED') })]),
    ]), 'Công ty Sầu riêng Cổ Chiên');
    expect(text.split('\n')[0]).toBe('[Công ty Sầu riêng Cổ Chiên] báo (10/01–13/01):');
    expect(text).toContain('- Mặn tại Phà Cổ Chiên dự kiến vượt ngưỡng sầu riêng 0,5‰ từ ngày 12/01, '
      + 'nên trữ nước ngọt vào ao, mương vườn chậm nhất ngày 11/01.');
  });

  it('tells rice farmers to take water into the field and stop pumping from the canal', () => {
    const rice = (extra: object) => row({ cropLabel: 'Lúa', stageName: 'Đẻ nhánh', threshold: 4, ...extra });
    const text = zaloMessage(bulletin([
      station('Cầu Cả Mới Lớn - GQ - KG', [rice({ verdict: 'YELLOW', fillBy: '2025-01-11', days: days('SAFE', 'SAFE', 'EXCEED') })]),
      station('Phà Thủy Liễu - GQ - KG', [rice({ verdict: 'RED', days: days('EXCEED', 'EXCEED') })]),
    ]), 'Công ty Lúa gạo Gò Quao');
    expect(text).toContain('- Mặn tại Cầu Cả Mới Lớn dự kiến vượt ngưỡng lúa 4‰ từ ngày 12/01, '
      + 'nên lấy nước vào ruộng chậm nhất ngày 11/01, ngưng bơm nước kênh từ ngày 12/01.');
    expect(text).toContain('- Mặn tại Phà Thủy Liễu dự kiến vượt ngưỡng lúa 4‰ từ ngày 10/01, ngưng bơm nước kênh vào ruộng.');
  });

  it('says to stop taking river water when salinity is already above the threshold today', () => {
    const text = zaloMessage(bulletin([station('Thành Thành Công - GT - BT', [row({ verdict: 'RED', days: days('EXCEED', 'EXCEED') })])]), 'DN');
    expect(text).toContain('từ ngày 10/01, nên dùng nước đã trữ trong ao, mương vườn, ngưng lấy nước sông.');
  });

  it('covers risk days, a safe week, a silent station and aquaculture ranges', () => {
    const text = zaloMessage(bulletin([
      station('A - X - BT', [row({ days: days('SAFE', 'RISK', 'SAFE', 'SAFE') })]),
      station('B', [row({})]),
      station('C', [row({})], false),
      station('D', [row({ cropLabel: 'Nuôi tôm càng xanh', aquaculture: true, threshold: 10, minThreshold: 0.5, days: days('SAFE', 'EXCEED') })]),
    ]), null);
    expect(text.split('\n')[0]).toBe('Bản tin độ mặn (10/01–13/01):');
    expect(text).toContain('- Mặn tại A có thể vượt ngưỡng sầu riêng 0,5‰ từ ngày 11/01');
    expect(text).toContain('- Nước sông tại B dưới ngưỡng sầu riêng 0,5‰ cả tuần (10/01–13/01), lấy nước được.');
    expect(text).toContain('- Trạm C chưa có số đo mới');
    expect(text).toContain('- Độ mặn tại D dự kiến ra ngoài khoảng nuôi tôm càng xanh 0,5–10‰ từ ngày 11/01, ngưng lấy nước vào ao nuôi.');
  });

  it('writes one line per station and crop even with many fields, and adds the share link', () => {
    const text = zaloMessage(bulletin([station('B', [row({ fieldName: 'Hộ 1' }), row({ fieldName: 'Hộ 2' })])]), 'DN', 'https://x/ban-tin/t');
    expect(text.match(/^- /gm)).toHaveLength(1);
    expect(text).toContain('Xem chi tiết: https://x/ban-tin/t');
  });
});

describe('shortStationName', () => {
  it('drops the district and province codes', () => {
    expect(shortStationName('Phà Cổ Chiên - MCN - BT')).toBe('Phà Cổ Chiên');
    expect(shortStationName('Trạm Cần Thơ')).toBe('Trạm Cần Thơ');
  });
});
