import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  APP_DEFAULT_KEY, CHOICE_KEY, enableOnFirstAppRun, farmerDayLabel, farmerScheduleError, farmerVerdict, FARMER_VERDICT, MODE_KEY, parseChoice,
  readFarmerState, resetFarmerMemory, withStation, writeFarmerChoice, writeFarmerMode,
} from './farmerMode';
import type { WaterDayStatus } from '../api/fieldApi';

/** localStorage giả trong môi trường node của vitest */
function fakeStorage() {
  const data = new Map<string, string>();
  return {
    data,
    getItem: (k: string) => data.get(k) ?? null,
    setItem: (k: string, v: string) => { data.set(k, v); },
    removeItem: (k: string) => { data.delete(k); },
  };
}

/** Trình duyệt chặn lưu trữ: mọi lệnh đều ném lỗi */
const throwingStorage = {
  getItem: () => { throw new DOMException('blocked', 'SecurityError'); },
  setItem: () => { throw new DOMException('blocked', 'SecurityError'); },
  removeItem: () => { throw new DOMException('blocked', 'SecurityError'); },
};

describe('farmer mode storage', () => {
  beforeEach(() => resetFarmerMemory());
  afterEach(() => vi.unstubAllGlobals());

  it('is off with no choice by default', () => {
    vi.stubGlobal('localStorage', fakeStorage());
    expect(readFarmerState()).toEqual({ on: false, choice: null });
  });

  it('keeps the flag and the choice in localStorage', () => {
    const storage = fakeStorage();
    vi.stubGlobal('localStorage', storage);
    writeFarmerMode(true);
    writeFarmerChoice({ stationId: 3, cropCode: 'lua', plantedOn: '2026-11-01', varietyDays: 95 });
    expect(storage.data.get(MODE_KEY)).toBe('1');
    resetFarmerMemory();
    expect(readFarmerState()).toEqual({
      on: true, choice: { stationId: 3, cropCode: 'lua', plantedOn: '2026-11-01', varietyDays: 95 },
    });

    writeFarmerMode(false);
    writeFarmerChoice(null);
    expect(storage.data.has(MODE_KEY)).toBe(false);
    expect(storage.data.has(CHOICE_KEY)).toBe(false);
    expect(readFarmerState()).toEqual({ on: false, choice: null });
  });

  it('still works in memory when storage throws', () => {
    vi.stubGlobal('localStorage', throwingStorage);
    expect(readFarmerState()).toEqual({ on: false, choice: null });
    writeFarmerMode(true);
    writeFarmerChoice({ stationId: 5, cropCode: 'dua' });
    expect(readFarmerState()).toEqual({ on: true, choice: { stationId: 5, cropCode: 'dua' } });
  });

  it('works without any localStorage', () => {
    vi.stubGlobal('localStorage', undefined);
    writeFarmerMode(true);
    expect(readFarmerState().on).toBe(true);
  });

  it('drops broken or partial saved choices', () => {
    expect(parseChoice('not json')).toBeNull();
    expect(parseChoice('{"cropCode":"lua"}')).toBeNull();
    expect(parseChoice('{"stationId":"3","cropCode":"lua"}')).toBeNull();
    expect(parseChoice('{"stationId":3,"cropCode":""}')).toBeNull();
    expect(parseChoice('{"stationId":3,"cropCode":"lua","plantedOn":"01/11/2026","varietyDays":-1,"fieldId":7}'))
      .toEqual({ stationId: 3, cropCode: 'lua', fieldId: 7 });
  });
});

describe('enableOnFirstAppRun', () => {
  beforeEach(() => resetFarmerMemory());
  afterEach(() => vi.unstubAllGlobals());

  it('turns farmer mode on the first time the app opens', () => {
    const storage = fakeStorage();
    vi.stubGlobal('localStorage', storage);
    expect(enableOnFirstAppRun()).toBe(true);
    expect(readFarmerState().on).toBe(true);
    expect(storage.data.get(APP_DEFAULT_KEY)).toBe('1');
  });

  it('does not turn it back on after the user left it', () => {
    vi.stubGlobal('localStorage', fakeStorage());
    enableOnFirstAppRun();
    writeFarmerMode(false);
    expect(enableOnFirstAppRun()).toBe(false);
    expect(readFarmerState().on).toBe(false);
  });
});

describe('withStation', () => {
  it('keeps the crop and schedule', () => {
    expect(withStation({ stationId: 3, cropCode: 'lua', plantedOn: '2026-11-01', varietyDays: 95 }, 8))
      .toEqual({ stationId: 8, cropCode: 'lua', plantedOn: '2026-11-01', varietyDays: 95 });
  });

  it('drops the saved field, which belongs to its own station', () => {
    expect(withStation({ stationId: 3, cropCode: 'dua', fieldId: 7 }, 8)).toEqual({ stationId: 8, cropCode: 'dua' });
  });
});

describe('verdict labels', () => {
  it('says what to do in words, not only colour', () => {
    expect(farmerVerdict('GREEN').label).toBe('Lấy nước được');
    expect(farmerVerdict('YELLOW').label).toBe('Cẩn thận');
    expect(farmerVerdict('RED').label).toBe('Không lấy nước sông');
    expect(farmerVerdict('GREY').label).toBe('Chưa có số mới');
    expect(new Set(Object.values(FARMER_VERDICT).map((v) => v.icon)).size).toBe(4);
  });

  it('treats an unknown verdict as "no fresh data"', () => {
    expect(farmerVerdict('PURPLE')).toBe(FARMER_VERDICT.GREY);
    expect(farmerVerdict(undefined)).toBe(FARMER_VERDICT.GREY);
  });

  it('labels each day, with ranges for aquaculture', () => {
    const d = (status: WaterDayStatus, salinity: number | null = null, minThreshold: number | null = null) =>
      ({ status, salinity, minThreshold });
    expect(farmerDayLabel(d('SAFE'))).toBe('Lấy được');
    expect(farmerDayLabel(d('SAFE'), true)).toBe('Trong khoảng');
    expect(farmerDayLabel(d('EXCEED', 3))).toBe('Mặn');
    expect(farmerDayLabel(d('RISK'))).toBe('Có thể mặn');
    expect(farmerDayLabel(d('UNKNOWN'))).toBe('Chưa biết');
  });

  it('says whether the river is too salty or too fresh for aquaculture', () => {
    const d = (salinity: number) => ({ status: 'EXCEED' as const, salinity, minThreshold: 5 });
    expect(farmerDayLabel(d(38), true)).toBe('Quá mặn');
    expect(farmerDayLabel(d(3), true)).toBe('Quá ngọt');
    // Không có cận dưới: chỉ có thể là quá mặn
    expect(farmerDayLabel({ status: 'EXCEED', salinity: 3, minThreshold: null }, true)).toBe('Quá mặn');
  });
});

describe('farmerScheduleError', () => {
  it('needs a sowing date and a variety longer than the fixed stages', () => {
    expect(farmerScheduleError('', 95, 65)).toMatch(/ngày gieo/);
    expect(farmerScheduleError('2026-11-01', null, 65)).toMatch(/số ngày/);
    expect(farmerScheduleError('2026-11-01', 60, 65)).toMatch(/lớn hơn 65/);
    expect(farmerScheduleError('2026-11-01', 95, 65)).toBeNull();
  });
});
