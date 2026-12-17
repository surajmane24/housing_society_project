import type { HspClient } from './client';
import type { components } from './schema';

export type MyFlat = components['schemas']['MyFlat'];
export type MyFamilyInput = components['schemas']['MyFamilyRequest'];
export type MyFamilyResult = components['schemas']['MyFamilyResult'];
export type Proposal = components['schemas']['Proposal'];
export type ProposalPage = components['schemas']['PageResponseProposal'];
export type ConfirmLinksInput = components['schemas']['ConfirmLinksRequest'];
export type ConfirmItem = ConfirmLinksInput['items'][number];

/** My flats (S-18, US-9) and the link-residents proposals (S-16, US-10). */

export async function listMyFlats(client: HspClient): Promise<MyFlat[]> {
  const { data } = await client.GET('/api/v1/my-flats');
  if (!data) throw new Error('Empty response');
  return data;
}

export async function addMyFamily(client: HspClient, flatId: string, input: MyFamilyInput): Promise<MyFamilyResult> {
  const { data } = await client.POST('/api/v1/my-flats/{flatId}/family', { params: { path: { flatId } }, body: input });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function endMyFamily(
  client: HspClient,
  flatId: string,
  linkId: string,
  input: { date: string; version: number },
): Promise<MyFlat> {
  const { data } = await client.POST('/api/v1/my-flats/{flatId}/family/{linkId}/end', {
    params: { path: { flatId, linkId } },
    body: input,
  });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function listProposals(
  client: HspClient,
  filters: { page?: number; size?: number } = {},
): Promise<ProposalPage> {
  const { data } = await client.GET('/api/v1/flat-link-proposals', {
    params: {
      query: { ...(filters.page ? { page: filters.page } : {}), ...(filters.size ? { size: filters.size } : {}) },
    },
  });
  if (!data) throw new Error('Empty response');
  return data;
}

export async function confirmProposals(client: HspClient, input: ConfirmLinksInput): Promise<{ linked: number }> {
  const { data } = await client.POST('/api/v1/flat-link-proposals/confirm', { body: input });
  if (!data) throw new Error('Empty response');
  return data;
}
