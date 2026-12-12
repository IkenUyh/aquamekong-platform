import { describe, expect, it } from 'vitest';
import { dryseasonPresets, replayRangeError } from './replayApi';

describe('dryseasonPresets', () => {
  it('lists Dec–May seasons newest first, clipped to the data range', () => {
    expect(dryseasonPresets({ minDate: '2021-09-01', maxDate: '2024-03-15' })).toEqual([
      { label: 'Mùa khô 2023–2024', from: '2023-12-01', to: '2024-03-15' },
      { label: 'Mùa khô 2022–2023', from: '2022-12-01', to: '2023-05-31' },
      { label: 'Mùa khô 2021–2022', from: '2021-12-01', to: '2022-05-31' },
    ]);
  });

  it('skips seasons outside the data and handles missing data', () => {
    expect(dryseasonPresets({ minDate: '2024-06-01', maxDate: '2024-08-31' })).toEqual([]);
    expect(dryseasonPresets({ minDate: null, maxDate: null })).toEqual([]);
  });
});

describe('replayRangeError', () => {
  it('accepts up to 366 days counting both ends, like the backend', () => {
    expect(replayRangeError('2024-01-01', '2024-01-01')).toBeNull();
    expect(replayRangeError('2023-12-01', '2024-11-30')).toBeNull(); // 366 ngày (năm nhuận)
    expect(replayRangeError('2023-12-01', '2024-12-01')).toBe('Mỗi lần chỉ xem tối đa 366 ngày (khoảng đang chọn dài 367 ngày).');
  });

  it('rejects a reversed or incomplete range', () => {
    expect(replayRangeError('2024-03-02', '2024-03-01')).toBe('Ngày bắt đầu phải trước hoặc trùng ngày kết thúc.');
    expect(replayRangeError('', '2024-03-01')).toBe('Chọn đủ ngày bắt đầu và ngày kết thúc.');
  });
});
