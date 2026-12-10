import { describe, expect, it } from 'vitest';
import type { FertilizerInfo, StageNutrientRef } from '../api/fertilizerApi';
import {
  fertilizerSpecLine,
  formatCostDelta,
  formatPriceDate,
  stageNutrientSummary,
  validatePriceInput,
  validateScheduleInput,
} from './fertilizerPlan';

const kcl: FertilizerInfo = {
  code: 'kcl',
  name: 'KCl (Kali clorua)',
  role: 'PRIMARY',
  nPct: 0,
  p2o5Pct: 0,
  k2oPct: 60,
  caPct: 0,
  nutrientSource: 'QCVN',
  hasChloride: true,
  saltIndex: 116.3,
  saltIndexSource: 'Rader 1943',
  defaultPriceVndKg: 10000,
  priceSource: 'Tây Nam Bộ',
  priceAsOf: '2026-12-04',
  note: null,
};

describe('fertilizerPlan utils', () => {
  it('formats fertilizer spec line with nutrients, chloride flag and salt index', () => {
    expect(fertilizerSpecLine(kcl)).toBe('60% K₂O · có clo · chỉ số muối 116,3');
  });

  it('formats cost delta with sign and handles zero or null', () => {
    expect(formatCostDelta(null)).toBeNull();
    expect(formatCostDelta(0)).toBe('Không đổi (0 đồng)');
    expect(formatCostDelta(1_396_000)).toBe('+1,4 triệu đồng');
    expect(formatCostDelta(-50_000)).toBe('-50.000 đồng');
  });

  it('formats price date in dd/MM/yyyy', () => {
    expect(formatPriceDate('2026-12-04')).toBe('04/12/2026');
    expect(formatPriceDate(null)).toBeNull();
  });

  it('renders stage nutrient summary only when values exist', () => {
    const riceStage: StageNutrientRef = {
      stageCode: 'de_nhanh',
      stageName: 'Đẻ nhánh',
      nMinKgHa: 36,
      nMaxKgHa: 40,
      p2o5MinKgHa: 0,
      p2o5MaxKgHa: 0,
      k2oMinKgHa: 12,
      k2oMaxKgHa: 16,
      nSharePct: 40,
      p2o5SharePct: 0,
      k2oSharePct: 40,
      chlorideSensitive: false,
      source: '1P5G',
      chlorideSource: null,
      note: null,
    };
    expect(stageNutrientSummary(riceStage))
      .toBe('Giai đoạn đẻ nhánh (tham khảo 1 phải 5 giảm): 36–40 kg N/ha, 12–16 kg K₂O/ha.');

    const fruitStage: StageNutrientRef = {
      ...riceStage,
      stageCode: 'ca_nam',
      stageName: 'Cả năm',
      nMinKgHa: null,
      nMaxKgHa: null,
      k2oMinKgHa: null,
      k2oMaxKgHa: null,
      chlorideSensitive: true,
    };
    expect(stageNutrientSummary(fruitStage)).toBeNull();
  });

  it('validates schedule and price inputs', () => {
    expect(validateScheduleInput('2026-11-16', 'kcl', '50')).toBeNull();
    expect(validateScheduleInput('bad', 'kcl', '50')).toContain('ngày bón');
    expect(validateScheduleInput('2026-11-16', 'kcl', '0')).toContain('lớn hơn 0');
    expect(validatePriceInput('12500')).toBeNull();
    expect(validatePriceInput('-1')).toContain('lớn hơn 0');
  });
});
