import React, { useEffect, useRef } from 'react';
import { useFarmerMode } from '../hooks/useFarmerMode';
import { useForecast } from '../hooks/useForecast';
import { useStationsList } from '../hooks/useStations';
import { formatMeasuredAt, isReporting } from '../utils/salinity';
import { ForecastSummaryPanel } from './ForecastSummaryPanel';
import { ForecastChart } from './ForecastChart';
import { RecommendationPanel } from './RecommendationPanel';
import { AlertPanel } from './AlertPanel';
import { SalinityClimatologyCard } from './SalinityClimatologyCard';
import { SummaryMetricCards } from './SummaryMetricCards';
import { StationFieldsExposure } from './fields/ExposureBlock';

/**
 * Panel phải trang Bản đồ: khuyến nghị, cảnh báo, chỉ số chung luôn hiện.
 * Khi đã chọn trạm, chi tiết và dự báo của trạm lên đầu, trên danh sách khuyến nghị (có thể vài chục mục).
 */
export function RightPanel({ stationId }: { stationId: number | null }) {
  const { data: stations = [] } = useStationsList();
  const station = stations.find((s) => s.id === stationId);
  // Trạm mất tín hiệu không dự báo (ml-service cũng từ chối): không lấy lượt dự báo cũ đã lưu
  const silent = !!station && !isReporting(station.lastMeasuredAt);
  const { data: forecasts = [], isLoading } = useForecast(silent ? null : stationId);
  const stationName = station?.name;
  const farmerMode = useFarmerMode().on;

  // Chọn trạm khác thì cuộn panel về đầu, nơi có dự báo của trạm (panel cuộn riêng trên desktop)
  const top = useRef<HTMLSpanElement>(null);
  useEffect(() => {
    if (stationId != null) top.current?.parentElement?.scrollTo({ top: 0 });
  }, [stationId]);

  if (stationId === null) {
    return (
      <>
        <RecommendationPanel />
        <AlertPanel />
        <div className="bg-white rounded-lg border border-dashed border-gray-300 p-4 text-sm text-gray-500 text-center">
          Chọn một trạm trên bản đồ để xem dự báo
        </div>
        <SummaryMetricCards />
      </>
    );
  }

  return (
    <>
      {/* hidden: không tính vào space-y của khung cha */}
      <span ref={top} hidden />
      {silent ? (
        <div className="card p-4 text-sm text-gray-600">
          <span className="font-medium text-gray-900">{stationName}</span> mất tín hiệu
          {station?.lastMeasuredAt && <>, số đo cuối {formatMeasuredAt(station.lastMeasuredAt)}</>}. Không dự báo khi trạm
          không có số đo mới trong 3 ngày.
        </div>
      ) : isLoading ? (
        <div className="text-sm text-gray-500 text-center">Đang tải dự báo...</div>
      ) : forecasts.length > 0 ? (
        <>
          <ForecastSummaryPanel forecasts={forecasts} stationName={stationName} />
          <div className="card p-4">
            <h3 className="font-semibold text-gray-800 text-sm mb-3">Dự báo độ mặn</h3>
            <ForecastChart forecasts={forecasts} />
          </div>
        </>
      ) : null}

      <StationFieldsExposure stationId={stationId} />
      {!farmerMode && <SalinityClimatologyCard stationId={stationId} />}

      <RecommendationPanel />
      <AlertPanel />
      <SummaryMetricCards />
    </>
  );
}
