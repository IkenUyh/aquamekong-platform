import apiClient from './client';

export interface FertilizerInfo {
  code: string;
  name: string;
  role: 'PRIMARY' | 'AMENDMENT';
  nPct: number | null;
  p2o5Pct: number | null;
  k2oPct: number | null;
  caPct: number | null;
  nutrientSource: string | null;
  hasChloride: boolean;
  saltIndex: number | null;
  saltIndexSource: string | null;
  defaultPriceVndKg: number | null;
  priceSource: string | null;
  /** YYYY-MM-DD */
  priceAsOf: string | null;
  note: string | null;
}

export interface FertilizerScheduleRequest {
  /** YYYY-MM-DD */
  plannedOn: string;
  fertilizerCode: string;
  amountKg: number;
}

export interface FertilizerScheduleItem {
  id: number;
  plannedOn: string;
  fertilizerCode: string;
  fertilizerName: string;
  role: 'PRIMARY' | 'AMENDMENT';
  amountKg: number;
  amountKgPerHa: number | null;
  inWindow: boolean;
  past: boolean;
  delayed: boolean;
  delayedTo: string | null;
  delayReason: string | null;
  swapped: boolean;
  adjustedFertilizerCode: string;
  adjustedFertilizerName: string;
  adjustedAmountKg: number;
  adjustedAmountKgPerHa: number | null;
  splitParts: number | null;
  splitGapDays: number | null;
  originalCostVnd: number | null;
  adjustedCostVnd: number | null;
  costDeltaVnd: number | null;
}

export interface FertilizerSupplement {
  kind: string;
  priority: 'HIGH' | 'MEDIUM' | 'LOW';
  message: string;
}

export interface FertilizerPriceUsed {
  fertilizerCode: string;
  fertilizerName: string;
  priceVndKg: number;
  isDefault: boolean;
  priceAsOf: string | null;
  priceSource: string | null;
}

export interface FertilizerCostSummary {
  originalTotalVnd: number | null;
  adjustedTotalVnd: number | null;
  deltaVnd: number | null;
  incomplete: boolean;
  pricesUsed: FertilizerPriceUsed[];
}

export interface StageNutrientRef {
  stageCode: string | null;
  stageName: string | null;
  nMinKgHa: number | null;
  nMaxKgHa: number | null;
  p2o5MinKgHa: number | null;
  p2o5MaxKgHa: number | null;
  k2oMinKgHa: number | null;
  k2oMaxKgHa: number | null;
  nSharePct: number | null;
  p2o5SharePct: number | null;
  k2oSharePct: number | null;
  chlorideSensitive: boolean;
  source: string | null;
  chlorideSource: string | null;
  note: string | null;
}

export interface FieldFertilizerPlan {
  items: FertilizerScheduleItem[];
  supplements: FertilizerSupplement[];
  costSummary: FertilizerCostSummary | null;
  customPrices: Record<string, number>;
  stageNutrient: StageNutrientRef | null;
  disclaimer: string;
}

export const fertilizerApi = {
  listCatalog: () => apiClient.get<FertilizerInfo[]>('/fertilizers').then((r) => r.data),
  getPlan: (fieldId: number) => apiClient.get<FieldFertilizerPlan | ''>(`/fields/${fieldId}/fertilizer-plan`)
    .then((r) => (r.status === 204 || !r.data ? null : r.data)),
  addSchedule: (fieldId: number, req: FertilizerScheduleRequest) =>
    apiClient.post<FertilizerScheduleItem>(`/fields/${fieldId}/fertilizer-schedules`, req).then((r) => r.data),
  updateSchedule: (fieldId: number, scheduleId: number, req: FertilizerScheduleRequest) =>
    apiClient.put<FertilizerScheduleItem>(`/fields/${fieldId}/fertilizer-schedules/${scheduleId}`, req).then((r) => r.data),
  removeSchedule: (fieldId: number, scheduleId: number) =>
    apiClient.delete(`/fields/${fieldId}/fertilizer-schedules/${scheduleId}`),
  setPrice: (fieldId: number, code: string, priceVndKg: number) =>
    apiClient.put(`/fields/${fieldId}/fertilizer-prices/${code}`, { priceVndKg }),
  resetPrice: (fieldId: number, code: string) =>
    apiClient.delete(`/fields/${fieldId}/fertilizer-prices/${code}`),
};
