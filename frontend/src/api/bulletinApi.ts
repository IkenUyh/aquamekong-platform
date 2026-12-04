import apiClient from './client';
import type { PlanVerdict, WaterDayStatus } from './fieldApi';

export interface BulletinDay {
  date: string;
  status: WaterDayStatus;
  salinity: number | null;
  riskSalinity: number | null;
  threshold: number | null;
  minThreshold: number | null;
}

export interface BulletinRow {
  cropLabel: string;
  stageName: string | null;
  fieldName: string | null;
  aquaculture: boolean;
  threshold: number;
  minThreshold: number | null;
  verdict: PlanVerdict;
  headline: string;
  safeDaysText: string | null;
  fillBy: string | null;
  waterNotes: string[];
  delayFertilizer: boolean;
  fertilizerNotes: string[];
  days: BulletinDay[];
}

export interface BulletinStation {
  stationId: number;
  stationName: string;
  province: string | null;
  latestSalinity: number | null;
  latestMeasuredAt: string | null;
  reporting: boolean;
  verdict: PlanVerdict;
  rows: BulletinRow[];
}

export interface BulletinSummary {
  overallVerdict: PlanVerdict;
  stationCount: number;
  rowCount: number;
  attentionCount: number;
  delayFertilizerCount: number;
  attentionCrops: string[];
}

export interface BulletinDto {
  title: string;
  generatedAt: string;
  fromDate: string;
  untilDate: string;
  showFieldNames: boolean;
  hasFertilizerAdvice: boolean;
  summary: BulletinSummary;
  stations: BulletinStation[];
}

export interface ShareRequest {
  title?: string | null;
  showFieldNames?: boolean;
}

export interface ShareStatusDto {
  active: boolean;
  id: number | null;
  title: string | null;
  showFieldNames: boolean;
  createdAt: string | null;
}

export interface ShareCreatedDto {
  id: number;
  token: string;
  title: string | null;
  showFieldNames: boolean;
  createdAt: string;
}

export const bulletinApi = {
  getMine: (showFieldNames?: boolean): Promise<BulletinDto> =>
    apiClient
      .get<BulletinDto>('/bulletin', {
        params: showFieldNames === undefined ? undefined : { showFieldNames },
      })
      .then((r) => r.data),

  getShareStatus: (): Promise<ShareStatusDto> =>
    apiClient.get<ShareStatusDto>('/bulletin/share').then((r) => r.data),

  createShare: (req: ShareRequest): Promise<ShareCreatedDto> =>
    apiClient.post<ShareCreatedDto>('/bulletin/share', req).then((r) => r.data),

  updateShare: (req: ShareRequest): Promise<ShareStatusDto> =>
    apiClient.patch<ShareStatusDto>('/bulletin/share', req).then((r) => r.data),

  revokeShare: (): Promise<void> =>
    apiClient.delete('/bulletin/share').then(() => undefined),

  getPublic: (token: string): Promise<BulletinDto> =>
    apiClient.get<BulletinDto>(`/bulletin/public/${encodeURIComponent(token)}`).then((r) => r.data),
};
