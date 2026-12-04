import { useQuery } from '@tanstack/react-query';
import { sowingApi, type SowingQuery } from '../api/sowingApi';

/** Lịch sử chỉ thêm một ngày mỗi ngày: giữ lâu */
const STALE = 60 * 60_000;

/** Lịch gieo theo trạm + cây + số ngày giống (form khai ruộng). null tắt truy vấn. */
export function useSowingCalendar(q: SowingQuery | null) {
  return useQuery({
    queryKey: ['sowing-calendar', q?.stationId ?? null, q?.cropCode ?? null, q?.varietyDays ?? null],
    queryFn: () => sowingApi.calendar(q as SowingQuery),
    enabled: q != null,
    staleTime: STALE,
  });
}

/** Lịch gieo cho vụ tới của một ruộng. Key dưới ['fields'] nên sửa ruộng thì tính lại. */
export function useFieldSowingCalendar(id: number | null) {
  return useQuery({
    queryKey: ['fields', 'sowing-calendar', id],
    queryFn: () => sowingApi.forField(id as number),
    enabled: id != null,
    staleTime: STALE,
  });
}

export function useSalinityClimatology(stationId: number | null) {
  return useQuery({
    queryKey: ['salinity-climatology', stationId],
    queryFn: () => sowingApi.climatology(stationId as number),
    enabled: stationId != null,
    staleTime: STALE,
  });
}
