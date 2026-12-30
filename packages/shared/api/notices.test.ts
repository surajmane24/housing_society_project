import { describe, expect, it, vi } from 'vitest';
import { createI18n } from '../i18n';
import { createHspClient } from './client';
import { ApiError, fieldErrorKeys } from './errors';
import {
  actOnNotice,
  changeNotice,
  createNotice,
  deleteNotice,
  describeNoticeError,
  discardNoticeFile,
  downloadNoticeFile,
  getNotice,
  getNoticeAudience,
  getNoticeReadSummary,
  isNoticeGone,
  isNotLinked,
  listAllNotices,
  listNoticeFeed,
  listNoticeReads,
  noticeFieldText,
  noticeHistoryRows,
  removeNoticeFile,
  uploadNoticeFile,
  type NoticeDetails,
} from './notices';

function setup() {
  const seen: { call: string; key: string | null; body: unknown }[] = [];
  const fetch = vi.fn(async (r: Request) => {
    const url = new URL(r.url);
    const text = await r.text();
    seen.push({
      call: `${r.method} ${url.pathname}${url.search}`,
      key: r.headers.get('Idempotency-Key'),
      body: text ? JSON.parse(text) : undefined,
    });
    return r.method === 'DELETE' ? new Response(null, { status: 204 }) : Response.json({ id: 'n1' });
  });
  return {
    client: createHspClient({ baseUrl: 'http://x', fetch: fetch as unknown as typeof globalThis.fetch }),
    seen,
  };
}
const t = createI18n('en').t;
const error = (status: number, code: string, details = {}) =>
  new ApiError({ status, code, message: 'server', details });

describe('notices API (F-008)', () => {
  it('the lists send only the filters that are set, the search without the spaces at its ends, and no text that is too short', async () => {
    const { client, seen } = setup();
    await listNoticeFeed(client, { category: '', unreadOnly: 'true', search: '\u00a0100% ', size: 20 });
    await listNoticeFeed(client, { category: 'NEWS', unreadOnly: '', search: 'a' });
    await listAllNotices(client, { status: 'EXPIRED', category: '', sort: 'publishedAt,asc', page: 2 });
    await listNoticeReads(client, 'n1', { show: 'NOT_READ', search: 'A-302' });
    expect(seen.map((s) => s.call)).toEqual([
      'GET /api/v1/notices?unreadOnly=true&size=20&q=100%25',
      'GET /api/v1/notices?category=NEWS',
      'GET /api/v1/all-notices?status=EXPIRED&sort=publishedAt%2Casc&page=2',
      'GET /api/v1/notices/n1/reads?show=NOT_READ&q=A-302',
    ]);
  });

  it('every write carries the version that was seen, a new notice the key of its form', async () => {
    const { client, seen } = setup();
    const form = { title: 'Water', category: 'NEWS', text: 'No water' } as const;
    await createNotice(client, 'k1', { ...form, publish: true, urgent: true, pinned: false });
    await changeNotice(client, 'n1', { ...form, version: 3 });
    await deleteNotice(client, 'n1', 4);
    await actOnNotice(client, 'n1', { action: 'publish', version: 5, urgent: false });
    await actOnNotice(client, 'n1', { action: 'pin', version: 6 });
    await actOnNotice(client, 'n1', { action: 'unpin', version: 7 });
    await actOnNotice(client, 'n1', { action: 'withdraw', version: 8, reason: 'wrong day' });
    expect(seen).toEqual([
      {
        call: 'POST /api/v1/notices',
        key: 'k1',
        body: { ...form, publish: true, urgent: true, pinned: false },
      },
      { call: 'PUT /api/v1/notices/n1', key: null, body: { ...form, version: 3 } },
      { call: 'DELETE /api/v1/notices/n1?version=4', key: null, body: undefined },
      { call: 'POST /api/v1/notices/n1/publish', key: null, body: { version: 5, urgent: false } },
      { call: 'POST /api/v1/notices/n1/pin', key: null, body: { version: 6 } },
      { call: 'POST /api/v1/notices/n1/unpin', key: null, body: { version: 7 } },
      { call: 'POST /api/v1/notices/n1/withdraw', key: null, body: { version: 8, reason: 'wrong day' } },
    ]);
  });

  it('reads one notice, the numbers before publishing and the read receipts', async () => {
    const { client, seen } = setup();
    await getNotice(client, 'n1');
    await getNoticeAudience(client);
    await getNoticeReadSummary(client, 'n1');
    expect(seen.map((s) => s.call)).toEqual([
      'GET /api/v1/notices/n1',
      'GET /api/v1/notices/audience',
      'GET /api/v1/notices/n1/reads/summary',
    ]);
  });
});

describe('files of a notice (N11 to N14)', () => {
  it('an upload never sends the name of the file on the device (AC-3.4)', async () => {
    const forms: FormData[] = [];
    const fetch = vi.fn(async (r: Request) => {
      forms.push(await r.formData());
      return Response.json({ id: 'f1', kind: 'PDF', sizeBytes: 1 }, { status: 201 });
    });
    const client = createHspClient({ baseUrl: 'http://x', fetch: fetch as unknown as typeof globalThis.fetch });
    expect(await uploadNoticeFile(client, new File(['x'], 'Flat 302 legal notice.pdf'))).toMatchObject({ id: 'f1' });
    expect((forms[0]!.get('file') as File).name).toBe('file');
    expect(new URL(fetch.mock.calls[0]![0].url).pathname).toBe('/api/v1/notice-files');
  });

  it('takes an upload back, takes a file off a notice with the version, and downloads under the name of the server', async () => {
    const { client, seen } = setup();
    await discardNoticeFile(client, 'f1');
    await removeNoticeFile(client, 'n1', 'f1', 3);
    expect(seen.map((s) => s.call)).toEqual([
      'DELETE /api/v1/notice-files/f1',
      'DELETE /api/v1/notices/n1/files/f1?version=3',
    ]);
    const fetch = vi.fn<(r: Request) => Promise<Response>>(async () => {
      return new Response('abc', { headers: { 'content-disposition': 'attachment; filename="notice-1.pdf"' } });
    });
    const file = await downloadNoticeFile(
      createHspClient({ baseUrl: 'http://x', fetch: fetch as unknown as typeof globalThis.fetch }),
      'n1',
      'f1',
    );
    expect([file.fileName, file.blob.size]).toEqual(['notice-1.pdf', 3]);
    expect(new URL(fetch.mock.calls[0]![0].url).pathname).toBe('/api/v1/notices/n1/files/f1');
  });
});

describe('errors of notices', () => {
  it('has own words for "changed by someone else" and the time of the next Urgent notice in India', () => {
    expect(describeNoticeError(error(409, 'CONCURRENT_MODIFICATION'), t)).toBe(
      'This notice was changed by someone else. Please open it again.',
    );
    expect(describeNoticeError(error(409, 'NOTICE_URGENT_LIMIT', { retryAt: '2026-12-25T01:10:00Z' }), t)).toBe(
      'At most 3 Urgent notices in 24 hours. The next one is possible after 25-Dec-2026, 6:40 AM.',
    );
    // B-067: the figure comes with the answer of the server
    expect(describeNoticeError(error(409, 'NOTICE_LIMIT', { most: 7, retryAt: '2026-12-25T01:10:00Z' }), t)).toBe(
      'At most 7 notices in 24 hours. The next one is possible after 25-Dec-2026, 6:40 AM.',
    );
    expect(describeNoticeError(error(409, 'NOTICE_PIN_LIMIT'), t)).toBe(
      'At most 3 notices can be pinned. Unpin one first.',
    );
  });

  it('tells "not linked to a flat" from "not available"', () => {
    const notLinked = error(403, 'NOTICES_NOT_LINKED');
    const gone = error(404, 'NOT_FOUND');
    expect([isNotLinked(notLinked), isNoticeGone(notLinked)]).toEqual([true, false]);
    expect([isNotLinked(gone), isNoticeGone(gone)]).toEqual([false, true]);
    expect([isNotLinked(error(403, 'FORBIDDEN')), isNoticeGone(new Error('x')), isNotLinked(null)]).toEqual([
      false,
      false,
      false,
    ]);
  });

  it('names the limits at the fields', () => {
    expect(noticeFieldText('title', 'validation.size', t, '2026-12-24')).toBe('Enter 3 to 120 characters');
    expect(noticeFieldText('text', 'validation.size', t, '2026-12-24')).toBe('Enter 3 to 5000 characters');
    expect(noticeFieldText('showUntil', 'validation.dateRange', t, '2026-12-24')).toBe(
      'Choose a date from 24-Dec-2026 to 24-Dec-2027',
    );
    expect(noticeFieldText('category', 'validation.required', t, '2026-12-24')).toBe('This field is required');
    expect(noticeFieldText('fileIds', 'validation.fileCount', t, '2026-12-24')).toBe(
      'At most 5 files can be attached.',
    );
    expect(noticeFieldText('category', 'validation.unknown', t, '2026-12-24')).toBe('This value is not valid');
  });

  it('gives the field errors of a refused save as keys', () => {
    const refused = new ApiError({
      status: 400,
      code: 'VALIDATION_FAILED',
      message: '',
      fieldErrors: [{ field: 'title', messageKey: 'validation.text', message: 'x' }],
    });
    expect(fieldErrorKeys(refused)).toEqual({ title: 'validation.text' });
    expect(fieldErrorKeys(new Error('x'))).toEqual({});
  });
});

describe('history of a notice (AC-7.3)', () => {
  const n = {
    id: 'n1',
    publishedAt: null,
    manage: { createdBy: { memberId: 'm', name: 'Asha Patil' }, createdAt: '2026-12-24T12:40:00Z', changedAt: null },
  } as unknown as NoticeDetails;

  it('shows only the steps that happened, also when the server sends null', () => {
    expect(noticeHistoryRows(n, t)).toEqual([
      { key: 'created', label: 'Created by', value: 'Asha Patil, 24-Dec-2026, 6:10 PM' },
    ]);
  });

  it('shows who withdrew it, when and why', () => {
    const by = { memberId: 'm2', name: 'Ravi' };
    const at = '2026-12-24T13:10:00Z';
    const all = {
      ...n,
      publishedAt: at,
      manage: {
        ...n.manage,
        publishedBy: by,
        changedBy: by,
        changedAt: at,
        withdrawnBy: by,
        withdrawnAt: at,
        withdrawReason: '<b>wrong day</b>',
      },
    } as NoticeDetails;
    expect(noticeHistoryRows(all, t).map((r) => [r.key, r.value])).toEqual([
      ['created', 'Asha Patil, 24-Dec-2026, 6:10 PM'],
      ['published', 'Ravi, 24-Dec-2026, 6:40 PM'],
      ['changed', 'Ravi, 24-Dec-2026, 6:40 PM'],
      ['withdrawn', 'Ravi, 24-Dec-2026, 6:40 PM'],
      ['withdrawReason', '<b>wrong day</b>'],
    ]);
  });

  it('a reader who is no manager has no history (AC-9.3)', () => {
    expect(noticeHistoryRows({ ...n, manage: null } as unknown as NoticeDetails, t)).toEqual([]);
  });
});
