import { describe, expect, it } from 'vitest';
import { bulletinImageFilename, formatBulletinClock, wrapLines } from './bulletinImage';

describe('bulletinImage helpers', () => {
  it('tạo tên file theo ngày đầu kỳ bản tin', () => {
    expect(bulletinImageFilename({ fromDate: '2026-03-10' })).toBe('ban-tin-do-man-2026-03-10.png');
  });

  it('định dạng giờ lập bản tin rõ ràng theo giờ địa phương', () => {
    const out = formatBulletinClock('2026-03-10T08:05:00+07:00');
    expect(out).toMatch(/^\d{2}:\d{2} ngày \d{2}\/\d{2}\/2026$/);
  });

  it('bẻ dòng giữ nguyên dấu tiếng Việt và cắt chuỗi URL dài', () => {
    const measure = (s: string) => s.length * 10;
    const lines = wrapLines('Nước sông mặn vượt ngưỡng cần hoãn bón phân đạm và kali', 160, measure);
    expect(lines.length).toBeGreaterThan(2);
    expect(lines.join(' ')).toBe('Nước sông mặn vượt ngưỡng cần hoãn bón phân đạm và kali');

    const urlLines = wrapLines('https://aquamekong.vn/ban-tin/abcDEF1234567890_xyz', 180, measure);
    expect(urlLines.length).toBeGreaterThan(1);
    expect(urlLines.join('')).toBe('https://aquamekong.vn/ban-tin/abcDEF1234567890_xyz');
  });
});
