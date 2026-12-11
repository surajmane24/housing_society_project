import type { RefreshTokenStore } from '@hsp/shared/auth';

/** A stand-in for the phone's protected storage in tests. */
export function memoryTokenStore(initial: string | null = null): RefreshTokenStore & { value: () => string | null } {
  let token = initial;
  return {
    get: async () => token,
    set: async (t) => {
      token = t;
    },
    clear: async () => {
      token = null;
    },
    value: () => token,
  };
}
