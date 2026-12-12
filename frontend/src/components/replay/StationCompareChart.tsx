import { useMemo } from 'react';
import { CartesianGrid, Line, LineChart, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import type { Replay } from '../../api/replayApi';
import { formatDay, formatNumber, formatSalinity, SALINITY_CLASS_COLORS } from '../../utils/salinity';
import { compareStations, sideSummary } from '../../utils/stationCompare';
import { shortStationName } from '../../utils/zaloMessage';

/** Trạm A nét liền màu chính, trạm B nét đứt xám: không dùng đỏ/vàng/xanh (dành cho mức mặn) */
const COLOR_A = '#0F3D5E';
const COLOR_B = '#64748B';

/**
 * Hai trạm trên một biểu đồ trong giai đoạn phát lại, ví dụ trạm gần cửa biển và trạm phía trên cùng sông, để thấy mặn
 * tới trạm nào trước. Người dùng tự chọn hai trạm (app không biết trạm nào cùng sông). Bấm biểu đồ để nhảy tới ngày đó.
 */
export interface ComparePick {
  a: number | null;
  b: number | null;
}

export function StationCompareChart({ replay, index, onPick, defaultStationId, pick, onPickStations }: {
  replay: Replay;
  index: number;
  onPick: (index: number) => void;
  /** Trạm đang chọn ở bản đồ, làm trạm A khi chưa chọn */
  defaultStationId: number | null;
  /** Giữ ở trang, để đổi giai đoạn (dựng lại phần phát) không mất hai trạm đã chọn */
  pick: ComparePick;
  onPickStations: (pick: ComparePick) => void;
}) {
  const idA = pick.a ?? defaultStationId;
  const idB = pick.b;
  const sorted = useMemo(() => [...replay.stations].sort((x, y) => x.name.localeCompare(y.name, 'vi')), [replay.stations]);
  const cmp = useMemo(() => compareStations(replay, idA, idB), [replay, idA, idB]);
  const data = useMemo(() => cmp?.data.map((d) => ({ ...d, label: formatDay(d.date) })) ?? [], [cmp]);

  const select = (value: number | null, onChange: (id: number | null) => void, label: string) => (
    <label className="flex items-center gap-2 text-sm text-gray-600">
      {label}
      <select className="field w-60 py-1.5" value={value ?? ''}
        onChange={(e) => onChange(e.target.value === '' ? null : Number(e.target.value))}>
        <option value="">Chọn trạm</option>
        {sorted.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
      </select>
    </label>
  );

  const top = cmp
    ? Math.max(...cmp.data.flatMap((d) => [d.a ?? 0, d.b ?? 0]), (cmp.sharedThreshold ?? 0) * 1.2)
    : 0;

  return (
    <section className="card p-4 space-y-3">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 className="text-sm font-semibold text-gray-900">So sánh hai trạm</h2>
          <p className="text-xs text-gray-500">
            Chọn trạm gần cửa biển và trạm phía trên cùng sông để thấy mặn tới trạm nào trước.
          </p>
        </div>
        <div className="flex flex-wrap gap-3">
          {select(idA, (a) => onPickStations({ ...pick, a }), 'Trạm A')}
          {select(idB, (b) => onPickStations({ ...pick, b }), 'Trạm B')}
        </div>
      </div>

      {!cmp ? (
        <p className="text-sm text-gray-500">
          {idA != null && idA === idB ? 'Hãy chọn hai trạm khác nhau.' : 'Chọn đủ hai trạm để vẽ độ mặn lớn nhất trong ngày của cả hai.'}
        </p>
      ) : (
        <>
          <p className="text-sm font-medium text-gray-900 num">{cmp.sentence}</p>
          <div className="h-[260px]">
            <ResponsiveContainer width="100%" height="100%">
              <LineChart
                data={data}
                margin={{ top: 5, right: 10, left: -20, bottom: 0 }}
                onClick={(e) => { if (e?.activeTooltipIndex != null) onPick(Number(e.activeTooltipIndex)); }}
              >
                <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#f1f5f9" />
                <XAxis dataKey="label" tick={{ fill: '#6b7280', fontSize: 12 }} axisLine={false} tickLine={false} minTickGap={24} />
                <YAxis domain={[0, top > 2 ? Math.ceil(top) : Math.ceil(top * 10) / 10]}
                  tick={{ fill: '#6b7280', fontSize: 12 }} axisLine={false} tickLine={false} />
                <Tooltip
                  labelFormatter={(_, p) => (p?.[0] ? `${formatDay(p[0].payload.date)}/${p[0].payload.date.slice(0, 4)}` : '')}
                  formatter={(v, key) => [
                    typeof v === 'number' ? `${formatSalinity(v)}‰` : 'không có số đo',
                    shortStationName((key === 'a' ? cmp.a : cmp.b).station.name),
                  ]}
                />
                {cmp.sharedThreshold != null && (
                  <ReferenceLine y={cmp.sharedThreshold} stroke={SALINITY_CLASS_COLORS.HIGH} strokeDasharray="4 4"
                    label={{ value: `Ngưỡng ${formatNumber(cmp.sharedThreshold)}‰`, position: 'insideTopRight', fill: SALINITY_CLASS_COLORS.HIGH, fontSize: 11 }} />
                )}
                <Line type="monotone" dataKey="a" stroke={COLOR_A} strokeWidth={2} dot={false} connectNulls={false} isAnimationActive={false} />
                <Line type="monotone" dataKey="b" stroke={COLOR_B} strokeWidth={2} strokeDasharray="6 4" dot={false} connectNulls={false} isAnimationActive={false} />
                <ReferenceLine x={data[index]?.label} stroke="#0F3D5E" strokeOpacity={0.4} />
              </LineChart>
            </ResponsiveContainer>
          </div>
          <ul className="grid gap-1 text-xs text-gray-600 sm:grid-cols-2 num">
            {([['A', cmp.a, COLOR_A, ''], ['B', cmp.b, COLOR_B, ' (nét đứt)']] as const).map(([k, s, color, dash]) => (
              <li key={k} className="flex items-start gap-2">
                <span className="mt-1.5 h-0.5 w-5 shrink-0" style={{ backgroundColor: color }} aria-hidden="true" />
                <span>
                  <span className="font-medium text-gray-800">{shortStationName(s.station.name)}</span>{dash}: {sideSummary(s)}
                </span>
              </li>
            ))}
          </ul>
          <p className="text-xs text-gray-500">
            {cmp.sharedThreshold == null ? 'Hai trạm có ngưỡng khác nhau, chọn cây trồng ở trên để so cùng một ngưỡng. ' : ''}
            Bấm vào biểu đồ để nhảy tới ngày đó.
          </p>
        </>
      )}
    </section>
  );
}
