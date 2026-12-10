import createClient, { type Middleware } from 'openapi-fetch';
import { REQUEST_ID_HEADER } from '../constants';
import { apiErrorFromProblem, networkApiError } from './errors';
import type { paths } from './schema';

/** The part of a session the client needs: the token to send and a way to get a new one after a 401. */
export interface ClientSession {
  getAccessToken(): string | null;
  /** Renews the session; true when there is a usable access token afterwards. */
  renew(): Promise<boolean>;
}

export interface HspClientOptions {
  baseUrl: string;
  /** The login session of the app (F-002). On a 401 for a request that carried a token, it is renewed once and the request is sent again. */
  session?: ClientSession;
  /** Alternative to `session` for simple cases and tests: returns the access token, or null when signed out. */
  getAccessToken?: () => string | null | undefined | Promise<string | null | undefined>;
  /** Language code sent as Accept-Language. */
  getLanguage?: () => string | null | undefined;
  /** Web only: send cookies (`credentials: 'include'`) to the auth paths, and to nothing else (ADR-006). */
  credentialsForAuthPaths?: boolean;
  /** Replaceable for tests. Defaults to the global fetch. This is the only place in the apps that touches fetch. */
  fetch?: typeof fetch;
}

/** The calls that need no login. They never carry an Authorization header: a stale one would make them fail (trap 5). */
const PUBLIC_AUTH_PATHS = ['/api/v1/auth/otp', '/api/v1/auth/login', '/api/v1/auth/refresh'];

const pathOf = (request: Request): string => new URL(request.url).pathname;
const isPublicAuthCall = (request: Request): boolean => PUBLIC_AUTH_PATHS.some((p) => pathOf(request).endsWith(p));
const isAuthCall = (request: Request): boolean => pathOf(request).includes('/api/v1/auth/');

/**
 * The one API client for web and mobile (AC-6.4, BR-10). Types come from the OpenAPI contract.
 * Any non-2xx response is thrown as `ApiError`; network failures are thrown as `ApiError` with code NETWORK_ERROR.
 */
export function createHspClient(options: HspClientOptions) {
  const baseFetch = options.fetch ?? ((input: Request) => globalThis.fetch(input));
  const send = async (request: Request): Promise<Response> => {
    try {
      return await baseFetch(request);
    } catch (cause) {
      throw networkApiError(cause);
    }
  };
  const client = createClient<paths>({
    baseUrl: options.baseUrl.replace(/\/+$/, ''),
    fetch: send,
  });
  // A copy of every request that carries a token, so it can be sent again after a renewal (a body can be read only once)
  const copies = new WeakMap<Request, Request>();

  const currentToken = async (): Promise<string | null | undefined> =>
    options.session ? options.session.getAccessToken() : options.getAccessToken ? await options.getAccessToken() : null;

  const middleware: Middleware = {
    async onRequest({ request }) {
      let out = request;
      if (options.credentialsForAuthPaths && isAuthCall(out)) {
        out = new Request(out, { credentials: 'include' });
      }
      if (!isPublicAuthCall(out)) {
        const token = await currentToken();
        if (token) out.headers.set('Authorization', `Bearer ${token}`);
      }
      const lang = options.getLanguage?.();
      if (lang) out.headers.set('Accept-Language', lang);
      if (options.session && out.headers.has('Authorization')) copies.set(out, out.clone());
      return out;
    },
    async onResponse({ request, response }) {
      let result = response;
      if (response.status === 401 && options.session && !isAuthCall(request)) {
        const copy = copies.get(request);
        if (copy && (await options.session.renew())) {
          const token = options.session.getAccessToken();
          if (token) {
            copy.headers.set('Authorization', `Bearer ${token}`);
            result = await send(copy);
          }
        }
      }
      copies.delete(request);
      if (result.ok) return result === response ? undefined : result;
      let body: unknown;
      try {
        body = await result.clone().json();
      } catch {
        body = undefined;
      }
      throw apiErrorFromProblem(result.status, body, result.headers.get(REQUEST_ID_HEADER));
    },
  };
  client.use(middleware);
  return client;
}

export type HspClient = ReturnType<typeof createHspClient>;
