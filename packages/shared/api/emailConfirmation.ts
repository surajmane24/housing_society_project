import type { HspClient } from './client';

/** F-010 US-6 (N8, N9): the logged-in person confirms his own e-mail address with a 6-digit code. Every call goes through the shared client. */

function need<T>(data: T | undefined): T {
  if (data === undefined || data === null) throw new Error('Empty response');
  return data;
}

/** Sends a code to the address of the profile (N8). `validUntil` is an ISO time. Errors: EMAIL_MISSING, EMAIL_ALREADY_CONFIRMED, RATE_LIMITED. */
export async function requestEmailCode(client: HspClient): Promise<{ validUntil: string }> {
  const { data } = await client.POST('/api/v1/me/email-confirmation');
  return need(data);
}

/** Checks the code (N9). Errors: EMAIL_CODE_WRONG (`triesLeft`), EMAIL_CODE_NOT_VALID. */
export async function verifyEmailCode(client: HspClient, code: string): Promise<boolean> {
  const { data } = await client.POST('/api/v1/me/email-confirmation/verify', { body: { code } });
  return need(data).emailConfirmed;
}
