import createClient, { type Middleware } from 'openapi-fetch';
import { REQUEST_ID_HEADER } from '../constants';
import { apiErrorFromProblem, networkApiError } from './errors';
import type { paths } from './schema';

export interface HspClientOptions {
  baseUrl: string;
  /** Returns the access token, or null/undefined when signed out (used from F-002 on). */
  getAccessToken?: () => string | null | undefined | Promise<string | null | undefined>;
  /** Language code sent as Accept-Language. */
  getLanguage?: () => string | null | undefined;
  /** Replaceable for tests. Defaults to the global fetch. This is the only place in the apps that touches fetch. */
  fetch?: typeof fetch;
}

/**
 * The one API client for web and mobile (AC-6.4, BR-10). Types come from the OpenAPI contract.
 * Any non-2xx response is thrown as `ApiError`; network failures are thrown as `ApiError` with code NETWORK_ERROR.
 */
export function createHspClient(options: HspClientOptions) {
  const baseFetch = options.fetch ?? ((input: Request) => globalThis.fetch(input));
  const client = createClient<paths>({
    baseUrl: options.baseUrl.replace(/\/+$/, ''),
    fetch: async (request: Request) => {
      try {
        return await baseFetch(request);
      } catch (cause) {
        throw networkApiError(cause);
      }
    },
  });

  const middleware: Middleware = {
    async onRequest({ request }) {
      const token = options.getAccessToken ? await options.getAccessToken() : null;
      if (token) request.headers.set('Authorization', `Bearer ${token}`);
      const lang = options.getLanguage?.();
      if (lang) request.headers.set('Accept-Language', lang);
      return request;
    },
    async onResponse({ response }) {
      if (response.ok) return undefined;
      let body: unknown;
      try {
        body = await response.clone().json();
      } catch {
        body = undefined;
      }
      throw apiErrorFromProblem(response.status, body, response.headers.get(REQUEST_ID_HEADER));
    },
  };
  client.use(middleware);
  return client;
}

export type HspClient = ReturnType<typeof createHspClient>;
