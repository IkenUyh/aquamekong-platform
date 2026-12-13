import React from 'react';
import {
  XAxis, YAxis, CartesianGrid, Tooltip,
  ResponsiveContainer, Area, AreaChart, ReferenceLine
} from 'recharts';
import type { SalinityForecast } from '../types';
import { formatDay, formatNumber, formatSalinity, SALINITY_CLASS_COLORS, SALINITY_THRESHOLD } from '../utils/salinity';

interface ForecastChartProps {
  forecasts: SalinityForecast[];
  /**
   * Vạch ngưỡng (‰), vd. ngưỡng của loại cây. Truyền vào thì trục Y luôn chứa vạch; bỏ trống thì vạch 4‰ và trục theo
   * dữ liệu như cũ (bảng bên của bản đồ: số nhỏ vẫn đọc được độ lên xuống).
   */
  threshold?: number;
  /** Mức cảnh báo (vàng) dưới ngưỡng, vd. ngưỡng lúa của vùng 2‰ */
  warnThreshold?: number;
  /** Lớp Tailwind cho chiều cao; "h-full" để vừa khung chứa (khung thấp hơn mà để 180px thì biểu đồ tràn, đè lên nút bên dưới) */
  heightClass?: string;
}

/** Đỉnh trục Y luôn chứa vạch ngưỡng (Recharts bỏ ReferenceLine nằm ngoài trục); dưới 2‰ làm tròn 0,1 cho khỏi bẹp */
function chartTop(dataMax: number, threshold: number): number {
  const top = Math.max(dataMax, threshold) * 1.15;
  return top < 2 ? Math.ceil(top * 10) / 10 : Math.ceil(top);
}

export function ForecastChart({ forecasts, heightClass = 'h-[180px]', threshold: thresholdProp, warnThreshold }: ForecastChartProps) {
  const threshold = thresholdProp ?? SALINITY_THRESHOLD;
  const data = forecasts.map((f) => ({
    date: formatDay(f.forecastDate),
    salinity: f.predictedSalinity,
    lower: f.lowerBound,
    upper: f.upperBound,
    // Mức có thể lên tới (mô hình rủi ro): vượt ngưỡng thì app báo sớm
    risk: f.riskSalinity ?? null,
    confidence: Math.round((f.confidenceLevel || 0) * 100),
  }));
  const hasRisk = data.some((d) => d.risk != null);

  return (
    <div className={`${heightClass} w-full`}>
      <ResponsiveContainer width="100%" height="100%">
        <AreaChart data={data} margin={{ top: 5, right: 10, left: -15, bottom: 0 }}>
          <defs>
            <linearGradient id="salinityGradient" x1="0" y1="0" x2="0" y2="1">
              <stop offset="5%" stopColor="#0F3D5E" stopOpacity={0.3} />
              <stop offset="95%" stopColor="#0F3D5E" stopOpacity={0} />
            </linearGradient>
            <linearGradient id="confidenceGradient" x1="0" y1="0" x2="0" y2="1">
              <stop offset="5%" stopColor="#E2E8F0" stopOpacity={0.5} />
              <stop offset="95%" stopColor="#E2E8F0" stopOpacity={0.1} />
            </linearGradient>
          </defs>
          <CartesianGrid strokeDasharray="3 3" stroke="#F1F5F9" />
          <XAxis
            dataKey="date"
            tick={{ fill: '#64748b', fontSize: 10 }}
            axisLine={{ stroke: '#E2E8F0' }}
            tickLine={false}
          />
          <YAxis
            tick={{ fill: '#64748b', fontSize: 10 }}
            axisLine={{ stroke: '#E2E8F0' }}
            tickLine={false}
            domain={thresholdProp != null ? [0, (dataMax: number) => chartTop(dataMax, thresholdProp)] : undefined}
            label={{ value: '‰', position: 'insideTopLeft', fill: '#94a3b8', fontSize: 10 }}
          />
          <Tooltip
            contentStyle={{
              backgroundColor: '#ffffff',
              border: '1px solid #E2E8F0',
              borderRadius: '8px',
              fontSize: '11px',
              color: '#1e293b',
              boxShadow: '0 4px 6px rgba(0,0,0,0.05)'
            }}
            formatter={(value: number, name: string) => {
              const labels: Record<string, string> = {
                salinity: 'Dự báo',
                upper: 'Cận trên',
                lower: 'Cận dưới',
                risk: 'Có thể lên tới',
              };
              return [`${formatSalinity(value)}‰`, labels[name] || name];
            }}
          />
          {/* Confidence band */}
          <Area
            type="monotone"
            dataKey="upper"
            stroke="none"
            fill="url(#confidenceGradient)"
          />
          <Area
            type="monotone"
            dataKey="lower"
            stroke="none"
            fill="transparent"
          />
          <ReferenceLine
            y={threshold} stroke={SALINITY_CLASS_COLORS.HIGH} strokeDasharray="4 4"
            label={{ value: `${warnThreshold != null ? 'Nguy hiểm' : 'Ngưỡng'} ${formatNumber(threshold)}‰`, position: 'insideTopRight', fill: '#b91c1c', fontSize: 10 }}
          />
          {warnThreshold != null && (
            <ReferenceLine
              y={warnThreshold} stroke={SALINITY_CLASS_COLORS.MEDIUM} strokeDasharray="4 4"
              label={{ value: `Cảnh báo ${formatNumber(warnThreshold)}‰`, position: 'insideBottomRight', fill: '#a16207', fontSize: 10 }}
            />
          )}
          {hasRisk && (
            <Area
              type="monotone"
              dataKey="risk"
              stroke={SALINITY_CLASS_COLORS.MEDIUM}
              strokeWidth={1.5}
              strokeDasharray="5 4"
              fill="none"
              dot={false}
            />
          )}
          {/* Main prediction line */}
          <Area
            type="monotone"
            dataKey="salinity"
            stroke="#0F3D5E"
            strokeWidth={2}
            fill="url(#salinityGradient)"
            dot={{ fill: '#0F3D5E', r: 3, strokeWidth: 0 }}
            activeDot={{ r: 5, fill: '#22d3ee', stroke: '#0F3D5E', strokeWidth: 2 }}
          />
        </AreaChart>
      </ResponsiveContainer>
    </div>
  );
}
