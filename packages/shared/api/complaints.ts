import { formatDateTime } from '../format/date';
import { complaintNumber } from '../format/complaints';
import { COMPLAINT_TEXTS, complaintSearch, type ComplaintText } from '../validation/complaints';
import type { HspClient } from './client';
import { ApiError, describeError, type Translate } from './errors';
import { download, multipart, type DownloadedFile, type PhoneFile } from './files';
import type { components } from './schema';

type S = components['schemas'];

/** What the raiser gets. Nothing internal has a place in these types (AC-4.4), and every screen of a resident takes only these. */
export type ResidentComplaint = S['ResidentComplaintView'];
export type ResidentComplaintItem = S['ResidentComplaintListItem'];
export type ResidentComplaintPage = S['PageResponseResidentComplaintListItem'];
export type ResidentEntry = S['ResidentEntry'];
/** What the raiser may do now. */
export type RaiserActions = S['ResidentActions'];
export type ComplaintPhoto = S['ResidentPhoto'];
export type ComplaintRating = S['ResidentRating'];

/** What a handler gets. */
export type HandlerComplaint = S['HandlerComplaintView'];
export type HandlerComplaintItem = S['HandlerComplaintListItem'];
export type HandlerComplaintPage = S['PageResponseHandlerComplaintListItem'];
export type HandlerEntry = S['HandlerEntry'];
export type HandlerPerson = S['HandlerPerson'];
export type ComplaintFigures = S['HandlerComplaintFigures'];

export type ComplaintInput = S['ComplaintForm'];
export type ComplaintRatingInput = S['ComplaintRatingForm'];
export type UploadedComplaintPhoto = S['UploadedComplaintPhoto'];

/**
 * Complaints (F-009). Two families of addresses: `/my-complaints` answers only with what the raiser may know, `/complaints` is for handlers. The
 * server decides who sees what; a screen of a resident never calls the second family.
 */

function need<T>(data: T | undefined): T {
  if (data === undefined || data === null) throw new Error('Empty response');
  return data;
}

/** Only what is set; the search text as the server reads it, and not at all while it cannot be searched for. */
const queryOf = (filters: object, search: string | undefined) =>
  Object.fromEntries(
    Object.entries({ ...filters, q: complaintSearch(search ?? '') ?? '' }).filter(
      ([, v]) => v !== undefined && v !== '',
    ),
  ) as never;

/** Every write carries the key of the form it comes from: the same form sent twice happens once (R-14). */
const paramsOf = (id: string, key: string) => ({ path: { id }, header: { 'Idempotency-Key': key } });

// ---- the raiser ----

export interface MyComplaintsFilters {
  page?: number;
  size?: number;
  /** One of `MY_COMPLAINTS_SHOWN`. */
  show?: string;
  /** As typed (`complaintSearch`). */
  search?: string;
}

/** R1: the own complaints the person may see now, newest first. */
export async function listMyComplaints(
  client: HspClient,
  filters: MyComplaintsFilters = {},
): Promise<ResidentComplaintPage> {
  const { search, ...rest } = filters;
  const { data } = await client.GET('/api/v1/my-complaints', { params: { query: queryOf(rest, search) } });
  return need(data);
}

/** R2: raises a complaint once (AC-2.6). */
export async function raiseComplaint(client: HspClient, key: string, form: ComplaintInput): Promise<ResidentComplaint> {
  const { data } = await client.POST('/api/v1/my-complaints', {
    params: { header: { 'Idempotency-Key': key } },
    body: form,
  });
  return need(data);
}

/** R3. The server marks the own Inbox items about it Read (AC-4.8). */
export async function getMyComplaint(client: HspClient, id: string): Promise<ResidentComplaint> {
  const { data } = await client.GET('/api/v1/my-complaints/{id}', { params: { path: { id } } });
  return need(data);
}

/** What the raiser does with his complaint (R4 to R8). `statusVersion` is the one he saw; a handler who is the raiser sends it too (design 0.7). */
export type RaiserStep = { key: string } & (
  | { step: 'comment'; text: string; photoIds: string[] }
  | { step: 'confirm'; statusVersion: number; rating?: ComplaintRatingInput }
  | { step: 'notSolved'; statusVersion: number; reason: string }
  | { step: 'withdraw'; statusVersion: number; reason: string }
  | { step: 'rate'; rating: ComplaintRatingInput }
);

export async function actAsRaiser(client: HspClient, id: string, s: RaiserStep): Promise<ResidentComplaint> {
  const params = paramsOf(id, s.key);
  switch (s.step) {
    case 'comment': {
      const body = { text: s.text, photoIds: s.photoIds };
      return need((await client.POST('/api/v1/my-complaints/{id}/comments', { params, body })).data);
    }
    case 'confirm': {
      const body = { statusVersion: s.statusVersion, ...(s.rating ? { rating: s.rating } : {}) };
      return need((await client.POST('/api/v1/my-complaints/{id}/confirm', { params, body })).data);
    }
    case 'notSolved': {
      const body = { statusVersion: s.statusVersion, reason: s.reason };
      return need((await client.POST('/api/v1/my-complaints/{id}/not-solved', { params, body })).data);
    }
    case 'withdraw': {
      const body = { statusVersion: s.statusVersion, ...(s.reason ? { reason: s.reason } : {}) };
      return need((await client.POST('/api/v1/my-complaints/{id}/withdraw', { params, body })).data);
    }
    case 'rate':
      return need((await client.POST('/api/v1/my-complaints/{id}/rating', { params, body: s.rating })).data);
  }
}

/** R9: a photo of the own complaint or of a comment. */
export async function downloadMyComplaintPhoto(
  client: HspClient,
  id: string,
  photoId: string,
): Promise<DownloadedFile> {
  const { data, response } = await client.GET('/api/v1/my-complaints/{id}/photos/{photoId}', {
    params: { path: { id, photoId } },
    parseAs: 'blob',
  });
  return download(response, data as Blob | undefined, 'complaint-photo');
}

/** R10: takes back a photo the raiser attached himself, while the complaint is not closed (AC-11.3). */
export async function removeMyComplaintPhoto(
  client: HspClient,
  id: string,
  photoId: string,
  key: string,
): Promise<void> {
  await client.DELETE('/api/v1/my-complaints/{id}/photos/{photoId}', {
    params: { path: { id, photoId }, header: { 'Idempotency-Key': key } },
  });
}

// ---- handlers ----

export interface ComplaintFilters {
  page?: number;
  size?: number;
  sort?: string;
  /** One or several of `COMPLAINT_STATUSES`, with commas between them. */
  status?: string;
  category?: string;
  about?: string;
  /** `ME`, `NONE` or the id of a handler. */
  assigned?: string;
  /** `'true'` or nothing. */
  pastTarget?: string;
  /** Days in India. */
  from?: string;
  to?: string;
  /** One of `COMPLAINT_RATING_FILTERS`. */
  rating?: string;
  /** As typed (`complaintSearch`). */
  search?: string;
}

/** H1: every complaint of the society. */
export async function listComplaints(client: HspClient, filters: ComplaintFilters = {}): Promise<HandlerComplaintPage> {
  const { search, status, ...rest } = filters;
  const query = queryOf({ ...rest, ...(status ? { status: status.split(',') } : {}) }, search);
  const { data } = await client.GET('/api/v1/complaints', { params: { query } });
  return need(data);
}

/** H2: the numbers above the list. */
export async function getComplaintFigures(client: HspClient): Promise<ComplaintFigures> {
  const { data } = await client.GET('/api/v1/complaints/figures');
  return need(data);
}

/** H3. */
export async function getComplaint(client: HspClient, id: string): Promise<HandlerComplaint> {
  const { data } = await client.GET('/api/v1/complaints/{id}', { params: { path: { id } } });
  return need(data);
}

/** H4: who can be assigned now. */
export async function listComplaintHandlers(client: HspClient): Promise<HandlerPerson[]> {
  const { data } = await client.GET('/api/v1/complaints/handlers');
  return need(data);
}

export type RemovalTarget = S['ComplaintRemovalForm']['target'];

/** What a handler does (H5 to H11, H13). `stateVersion` is the one he saw: a change by somebody else in between is refused (AC-8.7). */
export type HandlerStep = { key: string } & (
  | { step: 'assign'; stateVersion: number; memberId: string | null }
  | { step: 'workGivenTo'; stateVersion: number; text: string }
  | { step: 'start'; stateVersion: number }
  | { step: 'resolve'; stateVersion: number; note: string }
  | { step: 'reopen'; stateVersion: number; reason: string }
  | { step: 'category'; stateVersion: number; category: S['ComplaintCategoryForm']['category'] }
  | { step: 'entry'; kind: 'NOTE' | 'REPLY'; text: string; photoIds: string[] }
  | { step: 'remove'; target: RemovalTarget; targetId?: string; reason?: string }
);

export async function actAsHandler(client: HspClient, id: string, s: HandlerStep): Promise<HandlerComplaint> {
  const params = paramsOf(id, s.key);
  switch (s.step) {
    case 'assign': {
      const body = { stateVersion: s.stateVersion, ...(s.memberId ? { memberId: s.memberId } : {}) };
      return need((await client.PUT('/api/v1/complaints/{id}/assignee', { params, body })).data);
    }
    case 'workGivenTo': {
      const body = { stateVersion: s.stateVersion, text: s.text };
      return need((await client.PUT('/api/v1/complaints/{id}/work-given-to', { params, body })).data);
    }
    case 'start': {
      const body = { stateVersion: s.stateVersion };
      return need((await client.POST('/api/v1/complaints/{id}/start', { params, body })).data);
    }
    case 'resolve': {
      const body = { stateVersion: s.stateVersion, note: s.note };
      return need((await client.POST('/api/v1/complaints/{id}/resolve', { params, body })).data);
    }
    case 'reopen': {
      const body = { stateVersion: s.stateVersion, reason: s.reason };
      return need((await client.POST('/api/v1/complaints/{id}/reopen', { params, body })).data);
    }
    case 'category': {
      const body = { stateVersion: s.stateVersion, category: s.category };
      return need((await client.PUT('/api/v1/complaints/{id}/category', { params, body })).data);
    }
    case 'entry': {
      const body = { kind: s.kind, text: s.text, photoIds: s.photoIds };
      return need((await client.POST('/api/v1/complaints/{id}/entries', { params, body })).data);
    }
    case 'remove': {
      const body = {
        target: s.target,
        ...(s.targetId ? { targetId: s.targetId } : {}),
        ...(s.reason ? { reason: s.reason } : {}),
      };
      return need((await client.POST('/api/v1/complaints/{id}/removals', { params, body })).data);
    }
  }
}

/** H12: a photo of the complaint, a comment or an internal note. */
export async function downloadComplaintPhoto(client: HspClient, id: string, photoId: string): Promise<DownloadedFile> {
  const { data, response } = await client.GET('/api/v1/complaints/{id}/photos/{photoId}', {
    params: { path: { id, photoId } },
    parseAs: 'blob',
  });
  return download(response, data as Blob | undefined, 'complaint-photo');
}

// ---- photos that are on nothing yet ----

/** U1: sends one photo; its name stays on the device (AC-3.8). */
export async function uploadComplaintPhoto(client: HspClient, file: Blob | PhoneFile): Promise<UploadedComplaintPhoto> {
  const { data } = await client.POST('/api/v1/complaint-photos', {
    body: { file: '' } as never,
    bodySerializer: multipart({ file }, 'file'),
  });
  return need(data);
}

/** U2. */
export async function discardComplaintPhoto(client: HspClient, fileId: string): Promise<void> {
  await client.DELETE('/api/v1/complaint-photos/{fileId}', { params: { path: { fileId } } });
}

// ---- errors ----

/** The person has no current flat: no complaint at all, with its own text (AC-2.8). */
export const isComplaintsNotLinked = (error: unknown): boolean =>
  error instanceof ApiError && error.code === 'COMPLAINTS_NOT_LINKED';

/** The complaint is another one now than the person saw; what he typed is not lost, but he has to look at it again (AC-8.7). */
export const isComplaintChanged = (error: unknown): boolean =>
  error instanceof ApiError &&
  ['COMPLAINT_CHANGED', 'COMPLAINT_STEP_NOT_POSSIBLE', 'COMPLAINT_CLOSED', 'COMPLAINT_REOPEN_LIMIT'].includes(
    error.code,
  );

/** A key was used with other content: the next try is a new form. */
export const isComplaintAlreadySaved = (error: unknown): boolean =>
  error instanceof ApiError && error.code === 'COMPLAINT_ALREADY_SAVED';

/** The text of an error of a complaint, with the times, the status and the number it names. */
export function describeComplaintError(error: unknown, t: Translate, number?: number, now = Date.now()): string {
  if (!(error instanceof ApiError)) return describeError(error, t);
  const { details } = error;
  switch (error.code) {
    case 'COMPLAINT_STEP_NOT_POSSIBLE':
      return typeof details.complaintStatus === 'string'
        ? t('errors.COMPLAINT_STEP_NOT_POSSIBLE', { status: t(`complaintStatus.${details.complaintStatus}`) })
        : t('errors.COMPLAINT_CHANGED');
    case 'COMPLAINT_DAILY_LIMIT':
      return typeof details.nextAt === 'string'
        ? t('errors.COMPLAINT_DAILY_LIMIT', { nextAt: formatDateTime(details.nextAt) })
        : error.message;
    case 'COMPLAINT_COMMENT_RATE':
    case 'COMPLAINT_UPDATE_RATE': {
      const time = new Date(now + (Number(details.retryAfterSeconds) || 3600) * 1000).toISOString();
      return t(`errors.${error.code}`, { time: formatDateTime(time) });
    }
    case 'COMPLAINT_REOPEN_LIMIT':
      return number === undefined ? error.message : reopenLimitText(number, t);
    default:
      return describeError(error, t);
  }
}

/** AC-9.3: read before he tries, and when the server refuses. */
export const reopenLimitText = (number: number, t: Translate): string =>
  t('errors.COMPLAINT_REOPEN_LIMIT', { number: complaintNumber(number) });

/** The text of a message key at a text of a complaint, with the limits it names. */
export function complaintTextError(rule: ComplaintText, key: string, t: Translate): string {
  const { min, max } = COMPLAINT_TEXTS[rule];
  if (key === 'validation.size')
    return t(min > 1 ? 'complaints.form.size' : 'complaints.form.sizeMax', { min, max: max.toLocaleString('en-IN') });
  return t(key, { defaultValue: t('validation.invalid') });
}

/** The same for a field of the form of a complaint. */
export function complaintFieldText(field: string, key: string, t: Translate): string {
  if (field in COMPLAINT_TEXTS) return complaintTextError(field as ComplaintText, key, t);
  return t(key, { defaultValue: t('validation.invalid') });
}

/** What a photo of a complaint is refused with, where a complaint has other words than other files (AC-3.3, AC-3.11). */
export function complaintPhotoProblem(problem: unknown, t: Translate): string | undefined {
  const reason = problem instanceof ApiError ? (problem.details.reason ?? problem.code) : problem;
  if (reason === 'TYPE') return t('complaints.photo.onlyPhotos');
  if (reason === 'FILE_STORAGE_UNAVAILABLE') return t('complaints.photo.storageDown');
  return undefined;
}
