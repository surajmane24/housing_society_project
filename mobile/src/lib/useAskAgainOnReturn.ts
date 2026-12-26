import { useQueryClient, type QueryKey } from '@tanstack/react-query';
import { useFocusEffect } from 'expo-router';
import { useCallback, useRef } from 'react';

/**
 * Asks these queries again when the person comes back to the screen. On the phone a screen stays alive under the one opened from it, so "back"
 * would show what it knew before; on the web the page is made anew. The first time the queries ask by themselves.
 */
export function useAskAgainOnReturn(queryKey: QueryKey) {
  const queryClient = useQueryClient();
  const seen = useRef(false);
  const key = useRef(queryKey);
  useFocusEffect(
    useCallback(() => {
      if (seen.current) void queryClient.invalidateQueries({ queryKey: key.current });
      seen.current = true;
    }, [queryClient]),
  );
}
