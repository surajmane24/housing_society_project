import type { Me } from './auth';
import type { HspClient } from './client';
import type { PersonDetails } from './people';
import type { components } from './schema';

/** F-025 US-8 and US-9: the address the login codes go to is changed, by the person himself or by a Society Admin. */

export type EmailChangeState = components['schemas']['EmailChangeState'];
export type EmailChangeStep = EmailChangeState['step'];

const PATH = '/api/v1/me/login-email/change';

function need<T>(data: T | undefined): T {
  if (data === undefined || data === null) throw new Error('Empty response');
  return data;
}

export async function fetchEmailChange(client: HspClient): Promise<EmailChangeState> {
  return need((await client.GET(PATH)).data);
}

/** Begins again: a code goes to the current address. Error: RATE_LIMITED with `limit` EMAIL_CHANGE. */
export async function startEmailChange(client: HspClient): Promise<EmailChangeState> {
  return need((await client.POST(PATH)).data);
}

/** The code from the current mailbox. Errors: EMAIL_CODE_WRONG (`triesLeft`), EMAIL_CODE_NOT_VALID, CONCURRENT_MODIFICATION. */
export async function proveCurrentEmail(client: HspClient, code: string): Promise<EmailChangeState> {
  return need((await client.POST(`${PATH}/current-code`, { body: { code } })).data);
}

/** A code goes to the new address. Errors: EMAIL_UNCHANGED, EMAIL_CHANGE_NOT_PROVED, RATE_LIMITED. */
export async function enterNewEmail(client: HspClient, email: string): Promise<EmailChangeState> {
  return need((await client.POST(`${PATH}/new-address`, { body: { email } })).data);
}

/** The code from the new mailbox; the address is changed. Errors as above, and EMAIL_SHARE_LIMIT, EMAIL_COMMITTEE_SHARED on `email`. */
export async function finishEmailChange(client: HspClient, input: { email: string; code: string }): Promise<Me> {
  return need((await client.POST(`${PATH}/new-code`, { body: input })).data);
}

export async function cancelEmailChange(client: HspClient): Promise<void> {
  await client.DELETE(PATH);
}

/** A Society Admin gives somebody else another address (S-7). `confirmed`: he agreed to what follows (AC-9.3). */
export async function changePersonEmail(
  client: HspClient,
  id: string,
  input: { email: string; version: number; confirmed: true },
): Promise<PersonDetails> {
  return need((await client.PUT('/api/v1/people/{id}/login-email', { params: { path: { id } }, body: input })).data);
}
