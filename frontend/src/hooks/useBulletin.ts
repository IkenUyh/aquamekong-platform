import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { bulletinApi, type ShareRequest, type ShareStatusDto } from '../api/bulletinApi';

export const BULLETIN_KEY = ['bulletin', 'mine'] as const;
export const BULLETIN_SHARE_KEY = ['bulletin', 'share'] as const;

export function useMyBulletin(enabled = true, showFieldNames?: boolean) {
  return useQuery({
    queryKey: [...BULLETIN_KEY, showFieldNames ?? 'default'],
    queryFn: () => bulletinApi.getMine(showFieldNames),
    enabled,
  });
}

export function useBulletinShareStatus(enabled = true) {
  return useQuery({
    queryKey: BULLETIN_SHARE_KEY,
    queryFn: bulletinApi.getShareStatus,
    enabled,
  });
}

export function useCreateBulletinShare() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (req: ShareRequest) => bulletinApi.createShare(req),
    onSuccess: (created) => {
      qc.setQueryData<ShareStatusDto>(BULLETIN_SHARE_KEY, {
        active: true,
        id: created.id,
        title: created.title,
        showFieldNames: created.showFieldNames,
        createdAt: created.createdAt,
      });
      void qc.invalidateQueries({ queryKey: BULLETIN_KEY });
    },
  });
}

export function useUpdateBulletinShare() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (req: ShareRequest) => bulletinApi.updateShare(req),
    onSuccess: (updated) => {
      qc.setQueryData<ShareStatusDto>(BULLETIN_SHARE_KEY, updated);
      void qc.invalidateQueries({ queryKey: BULLETIN_KEY });
    },
  });
}

export function useRevokeBulletinShare() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: () => bulletinApi.revokeShare(),
    onSuccess: () => {
      qc.setQueryData<ShareStatusDto>(BULLETIN_SHARE_KEY, {
        active: false,
        id: null,
        title: null,
        showFieldNames: false,
        createdAt: null,
      });
      void qc.invalidateQueries({ queryKey: BULLETIN_KEY });
    },
  });
}

export function usePublicBulletin(token: string | undefined) {
  return useQuery({
    queryKey: ['bulletin', 'public', token],
    queryFn: () => bulletinApi.getPublic(token ?? ''),
    enabled: Boolean(token),
    staleTime: 0,
  });
}
