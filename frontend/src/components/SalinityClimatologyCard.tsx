import React from 'react';
import { Area, ComposedChart, Line, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { useSalinityClimatology } from '../hooks/useSowingCalendar';
import { formatDay, formatSalinity, SALINITY_CLASS_COLORS, SALINITY_THRESHOLD } from '../utils/salinity';
import { seasonsText, seasonWeeks } from '../utils/sowingCalendar';

/**
 * "Mùa mặn thường gặp": trung vị và P90 độ mặn cao nhất trong ngày theo tuần, qua các năm có số đo của trạm.
 * Chỉ chế độ đầy đủ (panel trạm trên bản đồ), không dùng trong chế độ Nông dân.
 */
export function SalinityClimatologyCard({ stationId }: { stationId: number }) {
  const { data, isLoading, isError } = useSalinityClimatology(stationId);
  if (isError || (!isLoading && (!data || data.weeks.length === 0))) return null;
  if (isLoading || !data) return <div className="card p-4 mb-4 text-sm text-gray-400">Đang tải mùa mặn thường gặp...</div>;

  const rows = seasonWeeks(data.weeks);
  return (
    <div className="card p-4 mb-4">
      <h3 className="font-semibold text-gray-800 text-sm">Mùa mặn thường gặp</h3>
      <p className="mb-2 text-xs text-gray-500 num">
        Độ mặn cao nhất trong ngày theo tuần: đường là mức thường gặp (trung vị), vùng tô là mức 9/10 năm không vượt (P90).
      </p>
      <div className="h-44 w-full">
        <ResponsiveContainer width="100%" height="100%">
          <ComposedChart data={rows} margin={{ top: 5, right: 10, left: -15, bottom: 0 }}>
            <XAxis dataKey="label" tick={{ fill: '#64748b', fontSize: 10 }} axisLine={{ stroke: '#E2E8F0' }}
              tickLine={false} interval={8} />
            <YAxis tick={{ fill: '#64748b', fontSize: 10 }} axisLine={{ stroke: '#E2E8F0' }} tickLine={false}
              label={{ value: '‰', position: 'insideTopLeft', fill: '#94a3b8', fontSize: 10 }} />
            <Tooltip
              contentStyle={{ backgroundColor: '#ffffff', border: '1px solid #E2E8F0', borderRadius: '8px', fontSize: '11px' }}
              labelFormatter={(label: string) => `Tuần từ ${label}`}
              formatter={(value: number, name: string) =>
                [`${formatSalinity(value)}‰`, name === 'p90' ? 'P90' : 'Trung vị']}
            />
            <Area type="monotone" dataKey="p90" stroke="none" fill="#0F3D5E" fillOpacity={0.15} />
            <Line type="monotone" dataKey="median" stroke="#0F3D5E" strokeWidth={2} dot={false} />
            <ReferenceLine y={SALINITY_THRESHOLD} stroke={SALINITY_CLASS_COLORS.HIGH} strokeDasharray="4 4" />
          </ComposedChart>
        </ResponsiveContainer>
      </div>
      <p className="mt-1 text-xs text-gray-500 num">
        Dựa trên {seasonsText(data.seasons)} ở trạm {data.stationName}
        {data.firstDate && data.lastDate && ` (số đo ${formatDay(data.firstDate)}/${data.firstDate.slice(0, 4)} – ${formatDay(data.lastDate)}/${data.lastDate.slice(0, 4)})`}.
        Chưa có mùa mặn kỷ lục 2015–2016 và 2019–2020.
      </p>
    </div>
  );
}
