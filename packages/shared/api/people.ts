import type { HspClient } from './client';
import type { components } from './schema';
import type { Me } from './auth';

export type PersonListItem = components['schemas']['PersonListItem'];
export type PersonDetails = components['schemas']['PersonDetails'];
export type PersonPage = components['schemas']['PageResponsePersonListItem'];
export type InviteInput = components['schemas']['InviteRequest'];
export type UpdatePersonInput = components['schemas']['UpdatePersonRequest'];
export type UpdateMeInput = components['schemas']['UpdateMeRequest'];
export type PersonStatus = PersonDetails['status'];
/** What the committee sees of a login address (F-025 AC-7.5). */
export type EmailState = PersonDetails['emailState'];
export type EmailSummary = components['schemas']['EmailSummary'];
/** The roles a Society Admin can give (AC-5.3); the same names as the backend `Role`. */
export const ROLES = ['SOCIETY_ADMIN', 'TREASURER', 'COMMITTEE_MEMBER', 'OWNER', 'TENANT', 'FAMILY_MEMBER'] as const;
export type RoleName = (typeof ROLES)[number];
/** Residents get their roles from their flat links (F-003 AC-10.6); only these can be given on the people screens. */
export const COMMITTEE_ROLES: readonly RoleName[] = ['SOCIETY_ADMIN', 'TREASURER', 'COMMITTEE_MEMBER'];
export const RESIDENT_ROLES: readonly RoleName[] = ['OWNER', 'TENANT', 'FAMILY_MEMBER'];
export const PERSON_STATUSES: readonly PersonStatus[] = ['INVITED', 'INVITE_EXPIRED', 'ACTIVE', 'DEACTIVATED'];

export interface PeopleFilters {
  search?: string;
  role?: string;
  status?: string;
  /** `'true'`: roles follow the flat links; `'false'`: "Not linked to a flat" (F-003 AC-10.5). */
  linked?: string;
  /** `MISSING`: "No e-mail address" (F-025 AC-7.5). */
  emailState?: string;
  page?: number;
  size?: number;
  /** `name` or `invitedAt`, with `,asc` or `,desc`. */
  sort?: string;
}

/** The typed calls of the people API. Every screen and hook goes through these; none uses fetch (AC-6.4). */

export async function listPeople(client: HspClient, filters: PeopleFilters): Promise<PersonPage> {
  const { search, role, status, linked, emailState, page, size, sort } = filters;
  const { data } = await client.GET('/api/v1/people', {
    params: {
      query: {
        ...(search ? { search } : {}),
        ...(role ? { role } : {}),
        ...(status ? { status } : {}),
        ...(linked === 'true' || linked === 'false' ? { linked: linked === 'true' } : {}),
        ...(emailState ? { emailState: emailState as EmailState } : {}),
        ...(page ? { page } : {}),
        ...(size ? { size } : {}),
        ...(sort ? { sort: [sort] } : {}),
      },
    },
  });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function fetchPerson(client: HspClient, id: string): Promise<PersonDetails> {
  const { data } = await client.GET('/api/v1/people/{id}', { params: { path: { id } } });
  if (!data) throw new Error('Empty response');
  return data;
}

/** How many people of the society cannot log in for want of an address; only with `PEOPLE_LOGIN_EMAIL`. */
export async function fetchEmailSummary(client: HspClient): Promise<EmailSummary> {
  const { data } = await client.GET('/api/v1/people/email-summary');
  if (!data) throw new Error('Empty response');
  return data;
}

export async function invitePerson(client: HspClient, input: InviteInput): Promise<PersonDetails> {
  const { data } = await client.POST('/api/v1/people', { body: input });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function updatePerson(client: HspClient, id: string, input: UpdatePersonInput): Promise<PersonDetails> {
  const { data } = await client.PUT('/api/v1/people/{id}', { params: { path: { id } }, body: input });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function changePersonMobile(
  client: HspClient,
  id: string,
  input: { mobile: string; version: number },
): Promise<PersonDetails> {
  const { data } = await client.PUT('/api/v1/people/{id}/mobile', { params: { path: { id } }, body: input });
  if (!data) throw new Error('Empty response');
  return data;
}

export type PersonAction = 'deactivate' | 'reactivate' | 'renew' | 'cancel';

/** Deactivate, reactivate, renew the invite or cancel it. Cancel answers 204, so there is no person to return. */
export async function personAction(
  client: HspClient,
  id: string,
  action: PersonAction,
  version: number,
): Promise<PersonDetails | null> {
  const params = { params: { path: { id } }, body: { version } };
  switch (action) {
    case 'deactivate':
      return (await client.POST('/api/v1/people/{id}/deactivate', params)).data ?? null;
    case 'reactivate':
      return (await client.POST('/api/v1/people/{id}/reactivate', params)).data ?? null;
    case 'renew':
      return (await client.POST('/api/v1/people/{id}/invite/renew', params)).data ?? null;
    case 'cancel':
      await client.POST('/api/v1/people/{id}/invite/cancel', params);
      return null;
  }
}

export async function updateMe(client: HspClient, input: UpdateMeInput): Promise<Me> {
  const { data } = await client.PUT('/api/v1/me', { body: input });
  if (!data) throw new Error('Empty response');
  return data;
}
