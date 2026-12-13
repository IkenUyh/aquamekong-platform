import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { replayApi } from '../api/replayApi';

export function useReplayBounds() {
  return useQuery({ queryKey: ['replay', 'bounds'], queryFn: replayApi.getBounds, staleTime: 10 * 60_000 });
}

/**
 * Dữ liệu lịch sử không đổi khi đang xem, nên không cần refetch.
 * threshold: một ngưỡng cho mọi trạm, undefined = ngưỡng rule của từng trạm.
 */
export function useReplay(from: string | undefined, to: string | undefined, threshold?: number) {
  return useQuery({
    queryKey: ['replay', from, to, threshold ?? null],
    queryFn: () => replayApi.getReplay(from!, to!, threshold),
    enabled: !!from && !!to,
    staleTime: Infinity,
    // Đổi ngưỡng hay giai đoạn: giữ bản cũ trên màn hình tới khi có bản mới, không về trạng thái "đang tải"
    placeholderData: keepPreviousData,
  });
}
