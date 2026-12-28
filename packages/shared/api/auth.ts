import type { HspClient } from './client';
import type { components } from './schema';
import type { TokenResult } from '../auth/session';

export type OtpResponse = components['schemas']['OtpResponse'];
export type Me = components['schemas']['MeDto'];
export type ActivationInput = components['schemas']['ActivationRequest'];
export type ClientType = components['schemas']['LoginRequest']['client'];

/** The typed calls of the login API. Every screen and hook goes through these; none uses fetch (AC-6.4). */

/** `deviceMark` (here and at the login): phone only, sent back as it was received, see `DeviceMarkStore`; the web app sends its cookie. */
export async function requestCode(client: HspClient, mobile: string, deviceMark?: string | null): Promise<OtpResponse> {
  const { data } = await client.POST('/api/v1/auth/otp', { body: deviceMark ? { mobile, deviceMark } : { mobile } });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function loginWithCode(
  client: HspClient,
  input: { codeRequestId: string; mobile: string; code: string; client: ClientType },
  deviceMark?: string | null,
): Promise<TokenResult> {
  const { data } = await client.POST('/api/v1/auth/login', { body: deviceMark ? { ...input, deviceMark } : input });
  if (!data) throw new Error('Empty response');
  return data;
}

/** Web sends no body (the cookie goes along); mobile sends its stored token. */
export async function renewWithToken(client: HspClient, refreshToken?: string): Promise<TokenResult> {
  const { data } = await client.POST('/api/v1/auth/refresh', refreshToken ? { body: { refreshToken } } : {});
  if (!data) throw new Error('Empty response');
  return data as TokenResult;
}

export async function logout(client: HspClient): Promise<void> {
  await client.POST('/api/v1/auth/logout');
}

export async function logoutAll(client: HspClient): Promise<void> {
  await client.POST('/api/v1/auth/logout-all');
}

export async function fetchMe(client: HspClient): Promise<Me> {
  const { data } = await client.GET('/api/v1/me');
  if (!data) throw new Error('Empty response');
  return data;
}

export async function activate(client: HspClient, input: ActivationInput): Promise<Me> {
  const { data } = await client.POST('/api/v1/me/activation', { body: input });
  if (!data) throw new Error('Empty response');
  return data;
}
