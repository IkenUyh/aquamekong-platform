/**
 * Trục Y "tròn" cho biểu đồ: bước 1, 2 hoặc 5 × 10ⁿ, bắt đầu từ 0, đỉnh là bội của bước và không thấp hơn max.
 * Recharts tự chia tickCount trên domain lẻ nên ra 0, 8, 16, 31; truyền ticks này thay vào.
 */
export function niceAxis(max: number, targetTicks = 5): { max: number; ticks: number[] } {
  const top = Number.isFinite(max) && max > 0 ? max : 1;
  const raw = top / targetTicks;
  const magnitude = 10 ** Math.floor(Math.log10(raw));
  const norm = raw / magnitude;
  const step = (norm <= 1 ? 1 : norm <= 2 ? 2 : norm <= 5 ? 5 : 10) * magnitude;
  const count = Math.ceil(top / step - 1e-9);
  // Làm tròn từng mốc: 0,1 × 3 không ra 0,30000000000000004
  const ticks = Array.from({ length: count + 1 }, (_, i) => Number((i * step).toPrecision(12)));
  return { max: ticks[ticks.length - 1], ticks };
}

/** Bỏ các điểm chưa có số liệu ở hai đầu chuỗi (vd hôm nay chưa có số đo ngày), giữ khoảng trống ở giữa. */
export function trimEmptyEnds<T>(points: T[], hasValue: (p: T) => boolean): T[] {
  const first = points.findIndex(hasValue);
  if (first === -1) return [];
  let last = points.length - 1;
  while (!hasValue(points[last])) last--;
  return points.slice(first, last + 1);
}
