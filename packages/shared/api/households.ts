import type { HspClient } from './client';
import type { components } from './schema';

export type LinkView = components['schemas']['LinkView'];
export type LinkResult = components['schemas']['LinkResult'];
import type { FlatDetails } from './structure';
export type OwnerHousehold = components['schemas']['OwnerHousehold'];
export type TenantHousehold = components['schemas']['TenantHousehold'];
export type PersonChoice = components['schemas']['PersonChoice'];
export type AddOwnerInput = components['schemas']['AddOwnerRequest'];
export type TransferInput = components['schemas']['TransferRequest'];
export type TenancyInput = components['schemas']['TenancyRequest'];
export type TenancyUpdateInput = components['schemas']['TenancyUpdate'];
export type CoTenantInput = components['schemas']['CoTenantRequest'];
export type FamilyInput = components['schemas']['FamilyAddRequest'];
export type EndPreviewInput = components['schemas']['EndPreviewRequest'];
export type EndPreview = components['schemas']['EndPreview'];
export type LinkDatesInput = components['schemas']['LinkDatesRequest'];
export type HistoryPage = components['schemas']['PageResponseLinkView'];
export type FamilyRelation = NonNullable<FamilyInput['familyRelation']>;
export type Household = LinkView['household'];
export type LinkRelation = LinkView['relation'];
export type PoliceVerification = NonNullable<TenancyInput['policeVerification']>;

/** The family relations of V11 and the backend `FamilyRelation`. */
export const FAMILY_RELATIONS: readonly FamilyRelation[] = [
  'SPOUSE',
  'SON',
  'DAUGHTER',
  'FATHER',
  'MOTHER',
  'BROTHER',
  'SISTER',
  'OTHER_RELATIVE',
];
export const POLICE_VERIFICATIONS: readonly PoliceVerification[] = ['NOT_RECORDED', 'PENDING', 'DONE'];

/** The typed calls of the owner, tenant and family endpoints of a flat (design 3.4). Every write sends the version. */

function flatPath(flatId: string) {
  return { params: { path: { flatId } } };
}

export async function addOwner(client: HspClient, flatId: string, input: AddOwnerInput): Promise<LinkResult> {
  const { data } = await client.POST('/api/v1/flats/{flatId}/owners', { ...flatPath(flatId), body: input });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function transferFlat(client: HspClient, flatId: string, input: TransferInput): Promise<FlatDetails> {
  const { data } = await client.POST('/api/v1/flats/{flatId}/transfer', { ...flatPath(flatId), body: input });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function startTenancy(client: HspClient, flatId: string, input: TenancyInput): Promise<FlatDetails> {
  const { data } = await client.POST('/api/v1/flats/{flatId}/tenancy', { ...flatPath(flatId), body: input });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function updateTenancy(
  client: HspClient,
  flatId: string,
  tenancyId: string,
  input: TenancyUpdateInput,
): Promise<FlatDetails> {
  const { data } = await client.PUT('/api/v1/flats/{flatId}/tenancy/{tenancyId}', {
    params: { path: { flatId, tenancyId } },
    body: input,
  });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function addCoTenant(
  client: HspClient,
  flatId: string,
  tenancyId: string,
  input: CoTenantInput,
): Promise<LinkResult> {
  const { data } = await client.POST('/api/v1/flats/{flatId}/tenancy/{tenancyId}/tenants', {
    params: { path: { flatId, tenancyId } },
    body: input,
  });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function moveOut(
  client: HspClient,
  flatId: string,
  tenancyId: string,
  input: { date: string; version: number },
): Promise<FlatDetails> {
  const { data } = await client.POST('/api/v1/flats/{flatId}/tenancy/{tenancyId}/move-out', {
    params: { path: { flatId, tenancyId } },
    body: input,
  });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function addFamily(client: HspClient, flatId: string, input: FamilyInput): Promise<LinkResult> {
  const { data } = await client.POST('/api/v1/flats/{flatId}/family', { ...flatPath(flatId), body: input });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function endLink(
  client: HspClient,
  flatId: string,
  linkId: string,
  input: { date: string; version: number },
): Promise<FlatDetails> {
  const { data } = await client.POST('/api/v1/flats/{flatId}/links/{linkId}/end', {
    params: { path: { flatId, linkId } },
    body: input,
  });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function makePrimary(
  client: HspClient,
  flatId: string,
  linkId: string,
  version: number,
): Promise<FlatDetails> {
  const { data } = await client.POST('/api/v1/flats/{flatId}/links/{linkId}/primary', {
    params: { path: { flatId, linkId } },
    body: { version },
  });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function correctLinkDates(
  client: HspClient,
  flatId: string,
  linkId: string,
  input: LinkDatesInput,
): Promise<FlatDetails> {
  const { data } = await client.PUT('/api/v1/flats/{flatId}/links/{linkId}/dates', {
    params: { path: { flatId, linkId } },
    body: input,
  });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function removeLinkByMistake(
  client: HspClient,
  flatId: string,
  linkId: string,
  version: number,
): Promise<FlatDetails> {
  const { data } = await client.DELETE('/api/v1/flats/{flatId}/links/{linkId}', {
    params: { path: { flatId, linkId }, query: { version } },
  });
  if (!data) throw new Error('Empty response');
  return data;
}

/** Who loses access if these links end (AC-8.x, US-10): shown before the confirm button of a transfer or a move-out. */
export async function endPreview(client: HspClient, flatId: string, input: EndPreviewInput): Promise<EndPreview> {
  const { data } = await client.POST('/api/v1/flats/{flatId}/end-preview', { ...flatPath(flatId), body: input });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function flatHistory(
  client: HspClient,
  id: string,
  filters: { page?: number; size?: number } = {},
): Promise<HistoryPage> {
  const { data } = await client.GET('/api/v1/flats/{id}/history', {
    params: {
      path: { id },
      query: { ...(filters.page ? { page: filters.page } : {}), ...(filters.size ? { size: filters.size } : {}) },
    },
  });
  if (!data) throw new Error('Empty response');
  return data;
}
