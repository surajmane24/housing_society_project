import type { HspClient } from './client';
import type { components } from './schema';

type S = components['schemas'];
export type InboxItem = S['InboxItem'];
export type InboxItemDetails = S['InboxItemDetails'];
export type InboxItemPage = S['InboxItemPage'];

/** F-010 inbox (N1 to N5): always the logged-in person's own items. Every call goes through the shared client. */

function need<T>(data: T | undefined): T {
  if (data === undefined || data === null) throw new Error('Empty response');
  return data;
}

export interface InboxFilters {
  page?: number;
  size?: number;
  unreadOnly?: boolean | string;
  /** A Category code such as `BILLS_PAYMENTS`; empty: all. */
  category?: string;
}

export async function listInboxItems(client: HspClient, f: InboxFilters = {}): Promise<InboxItemPage> {
  const query = Object.fromEntries(Object.entries(f).filter(([, v]) => v !== '' && v !== undefined && v !== false));
  const { data } = await client.GET('/api/v1/me/inbox-items', { params: { query: query as never } });
  return need(data);
}

export async function getUnreadCount(client: HspClient): Promise<number> {
  const { data } = await client.GET('/api/v1/me/inbox-items/unread-count');
  return need(data).count;
}

/** Opens an item without changing it (N3). */
export async function getInboxItem(client: HspClient, id: string): Promise<InboxItemDetails> {
  const { data } = await client.GET('/api/v1/me/inbox-items/{id}', { params: { path: { id } } });
  return need(data);
}

/** Marks one item read (N4); the first read time stays. */
export async function markInboxItemRead(client: HspClient, id: string): Promise<InboxItemDetails> {
  const { data } = await client.POST('/api/v1/me/inbox-items/{id}/read', { params: { path: { id } } });
  return need(data);
}

/** Marks every visible unread item read (N5); the number changed. */
export async function markAllInboxItemsRead(client: HspClient): Promise<number> {
  const { data } = await client.POST('/api/v1/me/inbox-items/read-all');
  return need(data).count;
}

// ---- F-010 slice C: the phone's push registration (N11, N12). Mobile only; the token never comes back from the server.

export type DeviceRegistrationRequest = S['DeviceRegistrationRequest'];

/** Registers (or refreshes) this phone for push in the current session (N11); throws `ApiError` (403 for a web session). */
export async function registerDevice(
  client: HspClient,
  installationId: string,
  body: DeviceRegistrationRequest,
): Promise<void> {
  await client.PUT('/api/v1/me/devices/{installationId}', { params: { path: { installationId } }, body });
}

/** Removes this phone's registration (N12); the phone calls it before the logout. No error when there is none. */
export async function unregisterDevice(client: HspClient, installationId: string): Promise<void> {
  await client.DELETE('/api/v1/me/devices/{installationId}', { params: { path: { installationId } } });
}
