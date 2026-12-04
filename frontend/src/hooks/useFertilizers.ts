import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { fertilizerApi, type FertilizerScheduleRequest } from '../api/fertilizerApi';

const CATALOG_KEY = ['fertilizers'];

/** Danh mục 10 phân bón theo hoạt chất kèm hàm lượng, clo, chỉ số muối và giá tham khảo */
export function useFertilizers(enabled = true) {
  return useQuery({
    queryKey: CATALOG_KEY,
    queryFn: fertilizerApi.listCatalog,
    enabled,
    staleTime: 60 * 60_000,
  });
}

/** Lịch bón phân và các điều chỉnh theo độ mặn của một ruộng cây trồng */
export function useFieldFertilizerPlan(fieldId: number | null) {
  return useQuery({
    queryKey: ['fields', 'fertilizer-plan', fieldId],
    queryFn: () => fertilizerApi.getPlan(fieldId as number),
    enabled: fieldId != null,
    staleTime: 5 * 60_000,
  });
}

function invalidateFieldPlans(queryClient: ReturnType<typeof useQueryClient>, fieldId: number) {
  void queryClient.invalidateQueries({ queryKey: ['fields', 'fertilizer-plan', fieldId] });
  void queryClient.invalidateQueries({ queryKey: ['fields', 'plan', fieldId] });
  void queryClient.invalidateQueries({ queryKey: ['recommendations'] });
}

export function useAddFertilizerSchedule(fieldId: number) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (req: FertilizerScheduleRequest) => fertilizerApi.addSchedule(fieldId, req),
    onSuccess: () => invalidateFieldPlans(queryClient, fieldId),
  });
}

export function useUpdateFertilizerSchedule(fieldId: number) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ scheduleId, req }: { scheduleId: number; req: FertilizerScheduleRequest }) =>
      fertilizerApi.updateSchedule(fieldId, scheduleId, req),
    onSuccess: () => invalidateFieldPlans(queryClient, fieldId),
  });
}

export function useRemoveFertilizerSchedule(fieldId: number) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (scheduleId: number) => fertilizerApi.removeSchedule(fieldId, scheduleId),
    onSuccess: () => invalidateFieldPlans(queryClient, fieldId),
  });
}

export function useSaveFertilizerPrice(fieldId: number) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ code, priceVndKg }: { code: string; priceVndKg: number }) =>
      fertilizerApi.setPrice(fieldId, code, priceVndKg),
    onSuccess: () => invalidateFieldPlans(queryClient, fieldId),
  });
}

export function useResetFertilizerPrice(fieldId: number) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (code: string) => fertilizerApi.resetPrice(fieldId, code),
    onSuccess: () => invalidateFieldPlans(queryClient, fieldId),
  });
}
