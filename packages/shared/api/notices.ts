import { formatDate, formatDateOnly, formatDateTime } from '../format/date';
import { noticeFileCounts } from '../format/notices';
import { NOTICE_FILE_LIMITS, NOTICE_LIMITS, noticeDayLimits, noticeSearch } from '../validation/notices';
import type { HspClient } from './client';
import { download, multipart, type DownloadedFile } from './files';
import { ApiError, describeError, type Translate } from './errors';
import type { components } from './schema';

type S = components['schemas'];
export type NoticeInput = S['NoticeForm'];
export type NoticeChangeInput = S['NoticeChange'];
export type NoticeFeedItem = S['NoticeFeedItem'];
export type NoticeFeedPage = S['PageResponseNoticeFeedItem'];
export type NoticeListItem = S['NoticeListItem'];
export type NoticeListPage = S['PageResponseNoticeListItem'];
export type NoticeDetails = S['NoticeDetails'];
export type NoticeManageView = S['NoticeManageView'];
export type NoticeFile = S['NoticeFileView'];
export type UploadedNoticeFile = S['UploadedNoticeFile'];
export type NoticeAudience = S['NoticeAudience'];
export type NoticeReadSummary = S['NoticeReadSummary'];
export type NoticeReadRow = S['NoticeReadRow'];
export type NoticeReadPage = S['PageResponseNoticeReadRow'];

/** Notices (F-008). Every call goes through the shared client; the server decides who sees what. */

function need<T>(data: T | undefined): T {
  if (data === undefined || data === null) throw new Error('Empty response');
  return data;
}

/** Only what is set; the search text as the server reads it, and not at all while it cannot be searched for. */
const queryOf = (filters: object, search: string | undefined) =>
  Object.fromEntries(
    Object.entries({ ...filters, q: noticeSearch(search ?? '') ?? '' }).filter(([, v]) => v !== undefined && v !== ''),
  ) as never;

export interface NoticeFeedFilters {
  page?: number;
  size?: number;
  category?: string;
  /** `'true'`: only the notices this person has not opened. */
  unreadOnly?: string;
  /** As typed (`noticeSearch`). */
  search?: string;
}

/** N1: the live notices, pinned first, then the newest; for a manager too (AC-8.3). */
export async function listNoticeFeed(client: HspClient, filters: NoticeFeedFilters = {}): Promise<NoticeFeedPage> {
  const { search, ...rest } = filters;
  const { data } = await client.GET('/api/v1/notices', { params: { query: queryOf(rest, search) } });
  return need(data);
}

/** N2. Opening a live notice is the read receipt of this person (AC-9.4): call it only to show the notice. */
export async function getNotice(client: HspClient, id: string): Promise<NoticeDetails> {
  const { data } = await client.GET('/api/v1/notices/{id}', { params: { path: { id } } });
  return need(data);
}

export interface AllNoticesFilters {
  page?: number;
  size?: number;
  sort?: string;
  status?: string;
  category?: string;
  /** As typed (`noticeSearch`). */
  search?: string;
}

/** N3: the notices of every status, for the committee. */
export async function listAllNotices(client: HspClient, filters: AllNoticesFilters = {}): Promise<NoticeListPage> {
  const { search, ...rest } = filters;
  const { data } = await client.GET('/api/v1/all-notices', { params: { query: queryOf(rest, search) } });
  return need(data);
}

/** N4: saves a notice once, as a draft or published at once: the same `key` with the same content gives the same notice (AC-2.7, 4.4). */
export async function createNotice(client: HspClient, key: string, form: NoticeInput): Promise<NoticeDetails> {
  const { data } = await client.POST('/api/v1/notices', {
    params: { header: { 'Idempotency-Key': key } },
    body: form,
  });
  return need(data);
}

/** N5. `version` is the one the person saw: a change by somebody else in between is refused (AC-2.5). */
export async function changeNotice(client: HspClient, id: string, change: NoticeChangeInput): Promise<NoticeDetails> {
  const { data } = await client.PUT('/api/v1/notices/{id}', { params: { path: { id } }, body: change });
  return need(data);
}

/** N7: only a draft can be deleted. */
export async function deleteNotice(client: HspClient, id: string, version: number): Promise<void> {
  await client.DELETE('/api/v1/notices/{id}', { params: { path: { id }, query: { version } } });
}

/** What a manager does with a notice, and the version he saw (N6, N8, N9). */
export type NoticeAction =
  | { action: 'publish'; version: number; urgent: boolean }
  | { action: 'pin' | 'unpin'; version: number }
  | { action: 'withdraw'; version: number; reason: string };

export async function actOnNotice(client: HspClient, id: string, a: NoticeAction): Promise<NoticeDetails> {
  const params = { path: { id } };
  const { version } = a;
  switch (a.action) {
    case 'publish':
      return need(
        (await client.POST('/api/v1/notices/{id}/publish', { params, body: { version, urgent: a.urgent } })).data,
      );
    case 'pin':
      return need((await client.POST('/api/v1/notices/{id}/pin', { params, body: { version } })).data);
    case 'unpin':
      return need((await client.POST('/api/v1/notices/{id}/unpin', { params, body: { version } })).data);
    case 'withdraw':
      return need(
        (await client.POST('/api/v1/notices/{id}/withdraw', { params, body: { version, reason: a.reason } })).data,
      );
  }
}

/** N11: sends one file; it belongs to nothing until a notice is saved with its id. Its name stays on the device (AC-3.4). */
export async function uploadNoticeFile(client: HspClient, file: Blob): Promise<UploadedNoticeFile> {
  const { data } = await client.POST('/api/v1/notice-files', {
    body: { file: '' } as never,
    bodySerializer: multipart({ file }, 'file'),
  });
  return need(data);
}

/** N12: takes back an upload that is on no notice yet. */
export async function discardNoticeFile(client: HspClient, fileId: string): Promise<void> {
  await client.DELETE('/api/v1/notice-files/{fileId}', { params: { path: { fileId } } });
}

/** N13: a file of a notice, under the name the server made for it. */
export async function downloadNoticeFile(client: HspClient, id: string, fileId: string): Promise<DownloadedFile> {
  const { data, response } = await client.GET('/api/v1/notices/{id}/files/{fileId}', {
    params: { path: { id, fileId } },
    parseAs: 'blob',
  });
  return download(response, data as Blob | undefined, 'notice-file');
}

/** N14: takes a file away in every status; nobody can open it from that moment (AC-3.7). */
export async function removeNoticeFile(client: HspClient, id: string, fileId: string, version: number): Promise<void> {
  await client.DELETE('/api/v1/notices/{id}/files/{fileId}', {
    params: { path: { id, fileId }, query: { version } },
  });
}

/** N10: how many people get the message (everybody but the publisher, Q21) and how many Urgent notices are left now. */
export async function getNoticeAudience(client: HspClient): Promise<NoticeAudience> {
  const { data } = await client.GET('/api/v1/notices/audience');
  return need(data);
}

/** N15: "Read by x of y people", only for a person with `NOTICE_READS_VIEW`. */
export async function getNoticeReadSummary(client: HspClient, id: string): Promise<NoticeReadSummary> {
  const { data } = await client.GET('/api/v1/notices/{id}/reads/summary', { params: { path: { id } } });
  return need(data);
}

/** The filter of the read receipts (backend `NoticeReadFilter`; no choice = `ALL`). */
export const NOTICE_READ_FILTERS = ['READ', 'NOT_READ', 'READ_BEFORE_UPDATE'] as const;

export interface NoticeReadFilters {
  page?: number;
  size?: number;
  show?: string;
  /** A name or a flat, as typed (`noticeSearch`). */
  search?: string;
}

/** N16: one row per reader, ordered by name, only for a person with `NOTICE_READS_VIEW`. */
export async function listNoticeReads(
  client: HspClient,
  id: string,
  filters: NoticeReadFilters = {},
): Promise<NoticeReadPage> {
  const { search, ...rest } = filters;
  const { data } = await client.GET('/api/v1/notices/{id}/reads', {
    params: { path: { id }, query: queryOf(rest, search) },
  });
  return need(data);
}

/** The person has no current flat and no role in the committee: no notice at all, with its own text (AC-10.4). */
export const isNotLinked = (error: unknown): boolean =>
  error instanceof ApiError && error.code === 'NOTICES_NOT_LINKED';

/** The notice does not exist for this person: withdrawn, expired, a draft, or never there; the server does not say which (AC-10.5). */
export const isNoticeGone = (error: unknown): boolean => error instanceof ApiError && error.status === 404;

/** The server refused the notice: what was read before must not stay on the page (AC-10.9). A broken connection is not a refusal. */
export const isRefused = (error: unknown): boolean =>
  error instanceof ApiError && error.status >= 400 && error.status < 500;

/** The text of an error of a notice: "changed by someone else" (AC-2.5) and the time of the next notice (AC-4.6, B-067) as a person reads it. */
export function describeNoticeError(error: unknown, t: Translate): string {
  if (error instanceof ApiError && error.code === 'CONCURRENT_MODIFICATION') return t('notices.changedBySomeoneElse');
  if (error instanceof ApiError && typeof error.details.retryAt === 'string')
    return t(`errors.${error.code}`, {
      defaultValue: error.message,
      ...error.details,
      retryAt: formatDateTime(error.details.retryAt),
    });
  return describeError(error, t);
}

export const urgentLimitText = (retryAt: string, t: Translate): string =>
  t('errors.NOTICE_URGENT_LIMIT', { retryAt: formatDateTime(retryAt) });

const LENGTHS: Record<string, { min: number; max: number }> = {
  title: { min: NOTICE_LIMITS.titleMin, max: NOTICE_LIMITS.titleMax },
  text: { min: NOTICE_LIMITS.textMin, max: NOTICE_LIMITS.textMax },
};

/** The text of a message key at a field of the notice form, with the limits it names. */
export function noticeFieldText(field: string, key: string, t: Translate, today: string): string {
  if (key === 'validation.dateRange') {
    const { min, max } = noticeDayLimits(today);
    return t(key, { min: formatDateOnly(min), max: formatDateOnly(max) });
  }
  if (key === 'validation.fileCount') return t('files.problem.TOO_MANY', { max: NOTICE_FILE_LIMITS.maxFiles });
  if (key === 'validation.size' && LENGTHS[field]) return t('notices.form.size', LENGTHS[field]);
  return t(key, { defaultValue: t('validation.invalid') });
}

/** "From the committee of <society> · 24-Dec-2026, 6:40 PM · Updated …" under the title (AC-9.3, 9.4). */
export const noticeLine = (n: NoticeDetails, society: string, t: Translate): string =>
  [
    t('notices.details.from', { society }),
    n.publishedAt ? formatDateTime(n.publishedAt) : t('notices.list.notPublished'),
    ...(n.updatedAt ? [t('notices.details.updated', { time: formatDateTime(n.updatedAt) })] : []),
  ].join(' · ');

/** Category, day and number of files of a notice in the feed (AC-8.1). */
export const noticeFeedFacts = (item: NoticeFeedItem, t: Translate): string =>
  [
    t(`noticeCategory.${item.category}`),
    formatDate(item.publishedAt),
    ...noticeFileCounts(item.pictures, item.pdfs, t),
  ].join(' · ');

/** Who did what and when, for the committee (AC-7.3); only the steps that happened. */
export function noticeHistoryRows(n: NoticeDetails, t: Translate): { key: string; label: string; value: string }[] {
  const m = n.manage;
  if (!m) return [];
  const row = (key: string, value: string) => ({ key, label: t(`notices.details.${key}`) as string, value });
  const step = (key: string, by: { name: string } | null | undefined, at: string | null | undefined) =>
    at ? [row(key, [by?.name, formatDateTime(at)].filter(Boolean).join(', '))] : [];
  return [
    ...step('created', m.createdBy, m.createdAt),
    ...step('published', m.publishedBy, n.publishedAt),
    ...step('changed', m.changedBy, m.changedAt),
    ...step('withdrawn', m.withdrawnBy, m.withdrawnAt),
    ...(m.withdrawReason ? [row('withdrawReason', m.withdrawReason)] : []),
  ];
}
