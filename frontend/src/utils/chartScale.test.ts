import { describe, expect, it } from 'vitest';
import { niceAxis, trimEmptyEnds } from './chartScale';

describe('niceAxis', () => {
  it('rounds the top up to a multiple of a 1, 2 or 5 step', () => {
    expect(niceAxis(34.1)).toEqual({ max: 40, ticks: [0, 10, 20, 30, 40] });
    expect(niceAxis(40.7)).toEqual({ max: 50, ticks: [0, 10, 20, 30, 40, 50] });
    expect(niceAxis(4.4)).toEqual({ max: 5, ticks: [0, 1, 2, 3, 4, 5] });
    expect(niceAxis(17)).toEqual({ max: 20, ticks: [0, 5, 10, 15, 20] });
  });

  it('keeps decimal steps exact and survives empty data', () => {
    expect(niceAxis(0.42).ticks).toEqual([0, 0.1, 0.2, 0.3, 0.4, 0.5]);
    expect(niceAxis(0)).toEqual({ max: 1, ticks: [0, 0.2, 0.4, 0.6, 0.8, 1] });
    expect(niceAxis(Number.NaN).max).toBe(1);
  });
});

describe('trimEmptyEnds', () => {
  const has = (p: { v: number | null }) => p.v != null;

  it('drops empty days at both ends but keeps gaps inside', () => {
    const points = [{ v: null }, { v: 1 }, { v: null }, { v: 2 }, { v: null }];
    expect(trimEmptyEnds(points, has)).toEqual([{ v: 1 }, { v: null }, { v: 2 }]);
  });

  it('returns nothing when no point has a value', () => {
    expect(trimEmptyEnds([{ v: null }], has)).toEqual([]);
  });
});
