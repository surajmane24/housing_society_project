import { useMutation, useQueryClient } from '@tanstack/react-query';
import type { HspClient } from '../client';
import { requestEmailCode, verifyEmailCode } from '../emailConfirmation';
import { meQueryKey } from './auth';

/** "Send code" (N8). */
export const useRequestEmailCode = (client: HspClient) => useMutation({ mutationFn: () => requestEmailCode(client) });

/** The code typed (N9): when it is right the profile is read again, so it shows "Confirmed". */
export function useVerifyEmailCode(client: HspClient) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (code: string) => verifyEmailCode(client, code),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: meQueryKey }),
  });
}
