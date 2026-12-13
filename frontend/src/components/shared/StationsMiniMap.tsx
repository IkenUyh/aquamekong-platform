import React from 'react';
import { MiniMap } from './MiniMap';
import {
  classifyAgainstThreshold, classifySalinity, formatNumber, formatSalinity, SALINITY_CLASS_COLORS, SALINITY_CLASS_LABELS,
  thresholdLegend, type SalinityClass,
} from '../../utils/salinity';

export interface StationPoint {
  id: number;
  name: string;
  latitude: number;
  longitude: number;
  /** Giá trị độ mặn để tô màu (hiện tại hoặc dự báo) */
  salinity: number | null | undefined;
}

const LEGEND_ORDER: SalinityClass[] = ['HIGH', 'MEDIUM', 'LOW', 'UNKNOWN'];

/**
 * Bản đồ nhỏ các trạm, tô màu theo thang độ mặn chung của app (utils/salinity).
 * threshold: tô theo một ngưỡng riêng (vd. ngưỡng của loại cây), chỉ vượt / trong ngưỡng.
 */
export function StationsMiniMap({ stations, height = '100%', focusId = null, threshold, onStationClick }: {
  stations: StationPoint[]; height?: string; focusId?: number | null; threshold?: number;
  onStationClick?: (stationId: number) => void;
}) {
  const classify = (v: number | null | undefined) =>
    threshold != null ? classifyAgainstThreshold(v, threshold) : classifySalinity(v);
  const legend = threshold != null
    ? thresholdLegend(threshold)
    : LEGEND_ORDER.map((cls) => ({ cls, label: SALINITY_CLASS_LABELS[cls] }));
  const markers = stations.map((s) => ({
    id: s.id,
    lat: s.latitude,
    lng: s.longitude,
    color: SALINITY_CLASS_COLORS[classify(s.salinity)],
    label: `${s.name}: ${formatSalinity(s.salinity)}‰`,
  }));

  return (
    <div className="relative h-full" style={{ height }}>
      <MiniMap markers={markers} height="100%" focusId={focusId}
        onMarkerClick={onStationClick ? (id) => onStationClick(Number(id)) : undefined} />
      <div className="absolute bottom-4 left-4 bg-white/90 backdrop-blur-sm p-3 rounded-lg shadow border border-gray-100 z-[1000] text-xs">
        <div className="font-semibold text-gray-700 mb-2">
          {threshold != null ? `Độ mặn so với ngưỡng ${formatNumber(threshold)}‰` : 'Độ mặn'}
        </div>
        {legend.map(({ cls, label }) => (
          <div key={cls} className="flex items-center gap-2 mb-1 last:mb-0">
            <span className="w-3 h-3 rounded-full" style={{ backgroundColor: SALINITY_CLASS_COLORS[cls] }} />
            {label}
          </div>
        ))}
      </div>
    </div>
  );
}
