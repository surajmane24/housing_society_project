export interface ApiFieldError {
  field: string;
  messageKey: string;
  message: string;
}

/** Every failed API call becomes one of these (AC-6.5). `status` 0 means the server could not be reached. */
export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly requestId?: string;
  readonly fieldErrors: ApiFieldError[];

  constructor(init: {
    status: number;
    code: string;
    message: string;
    requestId?: string;
    fieldErrors?: ApiFieldError[];
  }) {
    super(init.message);
    this.name = 'ApiError';
    this.status = init.status;
    this.code = init.code;
    if (init.requestId !== undefined) this.requestId = init.requestId;
    this.fieldErrors = init.fieldErrors ?? [];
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
