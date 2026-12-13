import { describe, expect, it } from 'vitest';
import { NO_ECONOMICS, type Crop } from '../api/cropApi';
import type { FieldProfile, FieldStage } from '../api/fieldApi';
import { pondLine, pondName, stageLine } from './fieldCard';

const crop = (category: Crop['category']): Crop => ({
  code: 'x', name: 'X', category, faoYield: null, faoNote: null, economics: NO_ECONOMICS, stages: [],
});
const stage = (code: string, name: string, day: number | null): FieldStage => ({ code, name, day, beforePlanting: false, pastHarvest: false });
const field = (over: Partial<FieldProfile>): FieldProfile => ({ plantedOn: null, varietyDays: null, pondVolumeM3: null, stage: null, ...over } as FieldProfile);

describe('stageLine', () => {
  it('shows the planting year for an orchard instead of thousands of days', () => {
    const durian = field({ stage: stage('ca_nam', 'Cả năm', 3103), plantedOn: '2018-06-15' });
    expect(stageLine(durian, crop('CROP'), false)).toBe('Cả năm · trồng năm 2018');
    expect(stageLine(field({ stage: stage('ca_nam', 'Cả năm', null) }), crop('CROP'), false)).toBe('Cả năm');
  });

  it('keeps the day count for seasonal crops and domestic water', () => {
    const rice = field({ stage: stage('lam_dong_tro', 'Làm đòng – trổ', 41), plantedOn: '2026-11-01', varietyDays: 95 });
    expect(stageLine(rice, crop('CROP'), true)).toBe('Làm đòng – trổ · ngày 41/95');
    expect(stageLine(field({ stage: stage('ca_vu', 'Cả vụ', 20) }), crop('AQUACULTURE'), false)).toBe('Cả vụ · ngày 20');
    expect(stageLine(field({ stage: stage('ca_nam', 'Cả năm', 30) }), crop('DOMESTIC_WATER'), false)).toBe('Cả năm · ngày 30');
  });
});

describe('pondLine', () => {
  it('calls an orchard pond a garden ditch', () => {
    expect(pondLine(field({ stage: stage('ca_nam', 'Cả năm', 1), pondVolumeM3: 800 }), crop('CROP'))).toBe('Mương vườn trữ nước ngọt 800 m³');
    expect(pondLine(field({ stage: stage('de_nhanh', 'Đẻ nhánh', 20), pondVolumeM3: 1500 }), crop('CROP'))).toBe('Ao trữ nước ngọt 1.500 m³');
    expect(pondLine(field({ stage: stage('ca_nam', 'Cả năm', 1) }), undefined)).toBe('Ao trữ nước ngọt');
    expect(pondName(field({ stage: stage('ca_nam', 'Cả năm', 1) }), crop('CROP'))).toBe('mương vườn');
    expect(pondName(field({ stage: stage('ca_vu', 'Cả vụ', 1) }), crop('AQUACULTURE'))).toBe('ao');
  });
});
