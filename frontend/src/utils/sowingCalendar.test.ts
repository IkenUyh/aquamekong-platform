import { describe, expect, it } from 'vitest';
import type { SowingCalendar, SowingCandidate, WeekStat } from '../api/sowingApi';
import {
  basisText, candidateFor, candidateLevel, pickedText, seasonOffset, seasonsText, seasonWeeks, suggestionLines,
} from './sowingCalendar';

const cand = (sowOn: string, over: Partial<SowingCandidate> = {}): SowingCandidate => ({
  sowOn, sensitiveFrom: '2027-01-05', sensitiveTo: '2027-02-08', harvestOn: '2027-03-10',
  yearsEvaluated: 5, yearsExceeded: 2, medianLossPercent: 10, worstLossPercent: 20, maxSalinity: 6, ...over,
});

const calendar = (over: Partial<SowingCalendar> = {}): SowingCalendar => ({
  status: 'SUGGEST', stationId: 44, stationName: 'Phà Cổ Chiên', cropCode: 'lua', varietyDays: 95,
  sensitiveStage: 'Làm đòng – trổ', sensitiveThreshold: 4, seasons: [2022, 2023, 2024, 2025, 2026],
  candidates: [cand('2026-12-05'), cand('2026-12-10'), cand('2027-02-28')],
  sow: [{ from: '2026-09-01', to: '2026-10-31', yearsExceeded: 0, yearsEvaluated: 5, medianLossPercent: 2 }],
  avoid: { from: '2027-01-24', to: '2027-02-03', yearsExceeded: 5, yearsEvaluated: 5, medianLossPercent: 27 },
  ...over,
});

describe('seasonOffset / candidateFor', () => {
  it('counts days from 01/09 on a non-leap year, outside March–August is null', () => {
    expect(seasonOffset('2026-09-01')).toBe(0);
    expect(seasonOffset('2027-02-28')).toBe(180);
    expect(seasonOffset('2028-02-29')).toBe(180);
    expect(seasonOffset('2027-03-01')).toBeNull();
    expect(seasonOffset('2027-08-31')).toBeNull();
  });

  it('matches a picked date of any year to the nearest candidate within 2 days', () => {
    const cal = calendar();
    expect(candidateFor(cal, '2025-12-06')?.sowOn).toBe('2026-12-05');
    expect(candidateFor(cal, '2026-12-08')?.sowOn).toBe('2026-12-10');
    expect(candidateFor(cal, '2028-02-29')?.sowOn).toBe('2027-02-28');
    expect(candidateFor(cal, '2026-12-20')).toBeNull();
    expect(candidateFor(cal, '2027-04-01')).toBeNull();
  });
});

describe('candidateLevel', () => {
  it('grades by share of years the sensitive stage met salt', () => {
    expect(candidateLevel(cand('2026-09-01', { yearsExceeded: 0 }))).toBe('GOOD');
    expect(candidateLevel(cand('2026-09-01', { yearsExceeded: 2 }))).toBe('SOME');
    expect(candidateLevel(cand('2026-09-01', { yearsExceeded: 3 }))).toBe('BAD');
    expect(candidateLevel(cand('2026-09-01', { yearsEvaluated: 2, yearsExceeded: 0 }))).toBe('UNKNOWN');
  });
});

describe('pickedText', () => {
  it('says when the panicle stage falls, how many years met salt and the likely loss', () => {
    expect(pickedText(cand('2026-12-05'), 4)).toBe(
      'Gieo ngày này: trổ khoảng 05/01 – 08/02, 2/5 năm gặp mặn trên 4‰, năng suất có thể giảm khoảng 10%. Thu hoạch khoảng 10/03.');
    expect(pickedText(cand('2026-09-01', { yearsExceeded: 0, medianLossPercent: 0 }), 4)).toBe(
      'Gieo ngày này: trổ khoảng 05/01 – 08/02, 5 năm qua chưa gặp mặn trên 4‰. Thu hoạch khoảng 10/03.');
    expect(pickedText(cand('2026-09-01', { yearsEvaluated: 2 }), 4)).toContain('chưa đủ năm có số đo');
  });
});

describe('suggestionLines / basisText', () => {
  it('gives the sow and avoid windows', () => {
    expect(suggestionLines(calendar())).toEqual([
      'Nên gieo: 01/09 – 31/10.',
      'Nên tránh: 24/01 – 03/02 (5/5 năm trổ gặp mặn).',
    ]);
  });

  it('explains each case without a suggestion', () => {
    expect(suggestionLines(calendar({ status: 'NO_SAFE_DATE' })))
      .toEqual(['Không có ngày gieo né được mặn trong mùa khô ở trạm này.']);
    expect(suggestionLines(calendar({ status: 'NONE_EXCEEDED' })))
      .toEqual(['5 năm qua chưa vượt ngưỡng, gieo theo lịch thời vụ của địa phương.']);
    expect(suggestionLines(calendar({ status: 'INSUFFICIENT_DATA', seasons: [2025, 2026] })))
      .toEqual(['Trạm này mới có 2 mùa khô 2025–2026 đủ số đo, cần ít nhất 3 mùa để gợi ý ngày gieo.']);
  });

  it('names the seasons and the station, and puts the local calendar first', () => {
    expect(basisText(calendar())).toBe(
      'Dựa trên 5 mùa khô 2022–2026 ở trạm Phà Cổ Chiên; lịch xuống giống của Sở NN&PTNT địa phương được ưu tiên.');
    expect(seasonsText([2024])).toBe('1 mùa khô 2024');
    expect(seasonsText([])).toBe('0 mùa khô');
  });
});

describe('seasonWeeks', () => {
  it('starts the chart in September so the dry season sits in the middle', () => {
    const week = (w: number, from: string): WeekStat => ({ week: w, from, median: 1, p90: 2, years: 5 });
    const rows = seasonWeeks([week(1, '2001-01-01'), week(35, '2001-08-27'), week(52, '2001-12-24'), week(34, '2001-08-20')]);
    expect(rows.map((r) => r.week)).toEqual([35, 52, 1, 34]);
    expect(rows[0].label).toBe('27/08');
  });
});
