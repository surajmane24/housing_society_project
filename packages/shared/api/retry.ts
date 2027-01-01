import { ApiError, describeError } from './errors';

/** So often a read is asked again before the screen shows the text of the error. */
const MOST_RETRIES = 2;
/** Limits that are over in a moment: too much at the same time, not too often. A change is never sent again by the app, so `society-busy` is not here. */
const FOR_A_MOMENT = ['requests-at-a-time', 'file-transfers'];

/** The server had no place for this request at this moment and did nothing. */
export const isRefusedForAMoment = (error: unknown): boolean =>
  error instanceof ApiError &&
  error.code === 'RATE_LIMITED' &&
  typeof error.details.limit === 'string' &&
  FOR_A_MOMENT.includes(error.details.limit);

/** For a screen with a text of its own when it could not be loaded: a refusal by any limit is said in its own words, with the time to wait (B-131). */
export const describeFailedRead = (error: unknown, t: Parameters<typeof describeError>[1], text: string): string =>
  error instanceof ApiError && error.code === 'RATE_LIMITED' && typeof error.details.limit === 'string'
    ? describeError(error, t)
    : text;

/** For a read that is not asked again after any other error (`retry`). */
export const retryWhenRefusedForAMoment = (failures: number, error: Error): boolean =>
  failures < MOST_RETRIES && isRefusedForAMoment(error);

/** How long to wait: what the server names, between 1 and 10 seconds; for a broken connection a little longer each time. */
export function readRetryDelay(attempt: number, error: unknown): number {
  if (isRefusedForAMoment(error)) {
    const seconds = Number((error as ApiError).details.retryAfterSeconds);
    return Math.min(Math.max(Number.isFinite(seconds) ? seconds : 2, 1), 10) * 1000;
  }
  return Math.min(500 * 2 ** attempt, 4000);
}

/**
 * The one rule of web and phone for asking again (B-120, D-48), for the `QueryClient` of both apps. A read: up to twice after a broken connection, a failure of
 * the server, or when it was refused for a moment; no other answer of the server (4xx) changes by asking again. A change: never. The person reads the text, the
 * form keeps what was typed, and one press sends it once.
 */
export const requestDefaults = {
  queries: {
    retry: (failures: number, error: unknown): boolean =>
      failures < MOST_RETRIES &&
      (isRefusedForAMoment(error) || !(error instanceof ApiError && error.status >= 400 && error.status < 500)),
    retryDelay: readRetryDelay,
  },
  mutations: { retry: false },
} as const;
