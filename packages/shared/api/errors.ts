import { formatWait } from '../format/wait';

export interface ApiFieldError {
  field: string;
  messageKey: string;
  message: string;
}

/** Properties of a problem+json body that are part of the standard shape; everything else goes to `details`. */
const STANDARD_PROBLEM_KEYS = new Set([
  'type',
  'title',
  'status',
  'detail',
  'instance',
  'code',
  'requestId',
  'fieldErrors',
]);

/** Every failed API call becomes one of these (AC-6.5). `status` 0 means the server could not be reached. */
export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly requestId?: string;
  readonly fieldErrors: ApiFieldError[];
  /** Extra properties of the problem, e.g. `triesLeft` (OTP_INCORRECT) or `retryAfterSeconds` (RATE_LIMITED). */
  readonly details: Record<string, unknown>;

  constructor(init: {
    status: number;
    code: string;
    message: string;
    requestId?: string;
    fieldErrors?: ApiFieldError[];
    details?: Record<string, unknown>;
  }) {
    super(init.message);
    this.name = 'ApiError';
    this.status = init.status;
    this.code = init.code;
    if (init.requestId !== undefined) this.requestId = init.requestId;
    this.fieldErrors = init.fieldErrors ?? [];
    this.details = init.details ?? {};
  }

  get isNetworkError(): boolean {
    return this.code === 'NETWORK_ERROR';
  }
}

/** Turns a problem+json body (or anything else) into an ApiError. Never throws. */
export function apiErrorFromProblem(status: number, body: unknown, headerRequestId?: string | null): ApiError {
  if (body && typeof body === 'object') {
    const p = body as Record<string, unknown>;
    const fieldErrors = Array.isArray(p.fieldErrors)
      ? (p.fieldErrors as unknown[]).flatMap((f): ApiFieldError[] => {
          if (!f || typeof f !== 'object') return [];
          const o = f as Record<string, unknown>;
          return [
            { field: String(o.field ?? ''), messageKey: String(o.messageKey ?? ''), message: String(o.message ?? '') },
          ];
        })
      : [];
    const details = Object.fromEntries(Object.entries(p).filter(([key]) => !STANDARD_PROBLEM_KEYS.has(key)));
    const detail = typeof p.detail === 'string' ? p.detail : typeof p.title === 'string' ? p.title : `HTTP ${status}`;
    return new ApiError({
      status,
      code: typeof p.code === 'string' ? p.code : 'UNKNOWN_ERROR',
      message: detail,
      ...(typeof p.requestId === 'string'
        ? { requestId: p.requestId }
        : headerRequestId
          ? { requestId: headerRequestId }
          : {}),
      fieldErrors,
      details,
    });
  }
  return new ApiError({
    status,
    code: 'UNKNOWN_ERROR',
    message: `HTTP ${status}`,
    ...(headerRequestId ? { requestId: headerRequestId } : {}),
  });
}

export function networkApiError(cause: unknown): ApiError {
  const message = cause instanceof Error ? cause.message : 'Network error';
  return new ApiError({ status: 0, code: 'NETWORK_ERROR', message });
}

/** The translate function of i18next, as far as we need it. */
// eslint-disable-next-line @typescript-eslint/no-explicit-any
export type Translate = (...args: any[]) => any;

/**
 * The text for an error (AC-8.8): the translation `errors.<CODE>` when there is one, else the text of the server, else a
 * general text. The extra properties of the problem are given to the translation (`{{triesLeft}}`, `{{retryAfterSeconds}}`).
 */
export function describeError(error: unknown, t: Translate): string {
  if (error instanceof ApiError) {
    // a waiting time is always shown by the one formatter (F-002/BUG-1), as `{{wait}}` in the text
    const seconds = Number(error.details.retryAfterSeconds);
    const wait = Number.isFinite(seconds) ? { wait: formatWait(seconds, t) } : {};
    // one code can be the answer of more than one limit; a text of its own is used when there is one, else the one for any limited request (B-004)
    const limit = error.details.limit;
    const keys = [
      ...(typeof limit === 'string' ? [`errors.${error.code}_${limit}`, `errors.${error.code}_REQUESTS`] : []),
      `errors.${error.code}`,
    ];
    return t(keys, {
      defaultValue: error.message || t('errors.UNKNOWN_ERROR'),
      ...error.details,
      ...wait,
    });
  }
  return t('errors.UNKNOWN_ERROR');
}

/** The field errors of a refused save as `{ field: messageKey }`, for a form that makes the texts itself. */
export function fieldErrorKeys(error: unknown): Record<string, string> {
  if (!(error instanceof ApiError)) return {};
  return Object.fromEntries(error.fieldErrors.map((f) => [f.field, f.messageKey]));
}

/**
 * The field errors of a failed call as `{ field: text }`, for showing them next to the form fields (AC-7.5). The text is
 * the translation of the message key when there is one, else the text of the server. Empty when it is not a field error.
 */
export function fieldErrorTexts(error: unknown, t: Translate): Record<string, string> {
  if (!(error instanceof ApiError)) return {};
  return Object.fromEntries(
    error.fieldErrors
      .filter((f) => f.field)
      .map((f) => [f.field, t(f.messageKey, { defaultValue: f.message || t('errors.VALIDATION_FAILED') })]),
  );
}
