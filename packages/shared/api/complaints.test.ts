import { describe, expect, it, vi } from 'vitest';
import { createI18n } from '../i18n';
import { createHspClient } from './client';
import {
  actAsHandler,
  actAsRaiser,
  complaintFieldText,
  complaintPhotoProblem,
  describeComplaintError,
  discardComplaintPhoto,
  downloadComplaintPhoto,
  downloadMyComplaintPhoto,
  getComplaint,
  getComplaintFigures,
  getMyComplaint,
  isComplaintAlreadySaved,
  isComplaintChanged,
  isComplaintsNotLinked,
  listComplaintHandlers,
  listComplaints,
  listMyComplaints,
  raiseComplaint,
  removeMyComplaintPhoto,
  uploadComplaintPhoto,
} from './complaints';
import { ApiError } from './errors';

function setup() {
  const seen: { call: string; key: string | null; body: unknown }[] = [];
  const fetch = vi.fn(async (r: Request) => {
    const url = new URL(r.url);
    const type = r.headers.get('Content-Type') ?? '';
    const text = type.startsWith('multipart') ? '' : await r.text();
    seen.push({
      call: `${r.method} ${url.pathname}${url.search}`,
      key: r.headers.get('Idempotency-Key'),
      body: text ? JSON.parse(text) : undefined,
    });
    if (url.pathname.includes('/photos/') && r.method === 'GET') return new Response(new Blob(['x']));
    return r.method === 'DELETE' ? new Response(null, { status: 204 }) : Response.json({ id: 'c1' });
  });
  return {
    client: createHspClient({ baseUrl: 'http://x', fetch: fetch as unknown as typeof globalThis.fetch }),
    seen,
  };
}
const t = createI18n('en').t;
const error = (status: number, code: string, details = {}) =>
  new ApiError({ status, code, message: 'server', details });

describe('complaints API (F-009)', () => {
  it('the raiser uses only the addresses of his own complaints, and sends the status version', async () => {
    const { client, seen } = setup();
    const form = { category: 'LIFT', about: 'COMMON_AREA', title: 'Lift', description: 'It stands still' } as const;
    await listMyComplaints(client, { show: 'NOT_CLOSED', search: ' c-10%\u00a0', size: 20 });
    await listMyComplaints(client, { show: 'ALL', search: 'a' });
    await raiseComplaint(client, 'k1', form);
    await getMyComplaint(client, 'c1');
    await actAsRaiser(client, 'c1', { step: 'comment', key: 'k2', text: 'Still wet', photoIds: ['p1'] });
    await actAsRaiser(client, 'c1', { step: 'confirm', key: 'k3', statusVersion: 3 });
    await actAsRaiser(client, 'c1', { step: 'confirm', key: 'k4', statusVersion: 3, rating: { stars: 5 } });
    await actAsRaiser(client, 'c1', { step: 'notSolved', key: 'k5', statusVersion: 3, reason: 'Still wet' });
    await actAsRaiser(client, 'c1', { step: 'withdraw', key: 'k6', statusVersion: 1, reason: '' });
    await actAsRaiser(client, 'c1', { step: 'rate', key: 'k7', rating: { stars: 2, text: 'slow' } });
    await downloadMyComplaintPhoto(client, 'c1', 'p1');
    await removeMyComplaintPhoto(client, 'c1', 'p1', 'k8');
    const mine = '/api/v1/my-complaints';
    expect(seen).toEqual([
      { call: `GET ${mine}?show=NOT_CLOSED&size=20&q=c-10%25`, key: null, body: undefined },
      { call: `GET ${mine}?show=ALL`, key: null, body: undefined },
      { call: `POST ${mine}`, key: 'k1', body: form },
      { call: `GET ${mine}/c1`, key: null, body: undefined },
      { call: `POST ${mine}/c1/comments`, key: 'k2', body: { text: 'Still wet', photoIds: ['p1'] } },
      { call: `POST ${mine}/c1/confirm`, key: 'k3', body: { statusVersion: 3 } },
      { call: `POST ${mine}/c1/confirm`, key: 'k4', body: { statusVersion: 3, rating: { stars: 5 } } },
      { call: `POST ${mine}/c1/not-solved`, key: 'k5', body: { statusVersion: 3, reason: 'Still wet' } },
      { call: `POST ${mine}/c1/withdraw`, key: 'k6', body: { statusVersion: 1 } },
      { call: `POST ${mine}/c1/rating`, key: 'k7', body: { stars: 2, text: 'slow' } },
      { call: `GET ${mine}/c1/photos/p1`, key: null, body: undefined },
      { call: `DELETE ${mine}/c1/photos/p1`, key: 'k8', body: undefined },
    ]);
  });

  it('a handler sends the state version with every step and never one with a text', async () => {
    const { client, seen } = setup();
    await listComplaints(client, {
      status: 'OPEN,IN_PROGRESS',
      category: 'LIFT',
      about: '',
      assigned: 'NONE',
      pastTarget: 'true',
      from: '2026-12-01',
      rating: 'LOW',
      sort: 'solveBy,asc',
      search: 'A-302',
      page: 1,
    });
    await getComplaintFigures(client);
    await getComplaint(client, 'c1');
    await listComplaintHandlers(client);
    await actAsHandler(client, 'c1', { step: 'assign', key: 'a', stateVersion: 7, memberId: 'm1' });
    await actAsHandler(client, 'c1', { step: 'assign', key: 'b', stateVersion: 8, memberId: null });
    await actAsHandler(client, 'c1', { step: 'workGivenTo', key: 'c', stateVersion: 9, text: '' });
    await actAsHandler(client, 'c1', { step: 'start', key: 'd', stateVersion: 9 });
    await actAsHandler(client, 'c1', { step: 'resolve', key: 'e', stateVersion: 9, note: 'Changed' });
    await actAsHandler(client, 'c1', { step: 'reopen', key: 'f', stateVersion: 9, reason: 'By mistake' });
    await actAsHandler(client, 'c1', { step: 'category', key: 'g', stateVersion: 9, category: 'OTHER' });
    await actAsHandler(client, 'c1', { step: 'entry', key: 'h', kind: 'NOTE', text: 'Call him', photoIds: [] });
    await actAsHandler(client, 'c1', { step: 'remove', key: 'i', target: 'PHOTO', targetId: 'p1' });
    await actAsHandler(client, 'c1', { step: 'remove', key: 'j', target: 'TITLE', reason: 'A name' });
    await downloadComplaintPhoto(client, 'c1', 'p1');
    const all = '/api/v1/complaints';
    expect(seen).toEqual([
      {
        call: `GET ${all}?category=LIFT&assigned=NONE&pastTarget=true&from=2026-12-01&rating=LOW&sort=solveBy%2Casc&page=1&status=OPEN&status=IN_PROGRESS&q=A-302`,
        key: null,
        body: undefined,
      },
      { call: `GET ${all}/figures`, key: null, body: undefined },
      { call: `GET ${all}/c1`, key: null, body: undefined },
      { call: `GET ${all}/handlers`, key: null, body: undefined },
      { call: `PUT ${all}/c1/assignee`, key: 'a', body: { stateVersion: 7, memberId: 'm1' } },
      { call: `PUT ${all}/c1/assignee`, key: 'b', body: { stateVersion: 8 } },
      { call: `PUT ${all}/c1/work-given-to`, key: 'c', body: { stateVersion: 9, text: '' } },
      { call: `POST ${all}/c1/start`, key: 'd', body: { stateVersion: 9 } },
      { call: `POST ${all}/c1/resolve`, key: 'e', body: { stateVersion: 9, note: 'Changed' } },
      { call: `POST ${all}/c1/reopen`, key: 'f', body: { stateVersion: 9, reason: 'By mistake' } },
      { call: `PUT ${all}/c1/category`, key: 'g', body: { stateVersion: 9, category: 'OTHER' } },
      { call: `POST ${all}/c1/entries`, key: 'h', body: { kind: 'NOTE', text: 'Call him', photoIds: [] } },
      { call: `POST ${all}/c1/removals`, key: 'i', body: { target: 'PHOTO', targetId: 'p1' } },
      { call: `POST ${all}/c1/removals`, key: 'j', body: { target: 'TITLE', reason: 'A name' } },
      { call: `GET ${all}/c1/photos/p1`, key: null, body: undefined },
    ]);
  });

  it('a photo goes to the upload address of complaints, not to the one of notices or bills', async () => {
    const { client, seen } = setup();
    await uploadComplaintPhoto(client, new Blob(['x']));
    await discardComplaintPhoto(client, 'f1');
    expect(seen.map((s) => s.call)).toEqual(['POST /api/v1/complaint-photos', 'DELETE /api/v1/complaint-photos/f1']);
  });
});

describe('errors of complaints', () => {
  it('names the status, the time and the number', () => {
    const now = Date.parse('2026-12-24T06:00:00Z');
    const text = (code: string, details = {}, number?: number) =>
      describeComplaintError(error(409, code, details), t, number, now);
    expect(text('COMPLAINT_STEP_NOT_POSSIBLE', { complaintStatus: 'CLOSED' })).toBe(
      'This is not possible for a complaint that is Closed.',
    );
    expect(text('COMPLAINT_DAILY_LIMIT', { nextAt: '2026-12-25T06:30:00Z' })).toBe(
      'You can raise at most 5 complaints in 24 hours. The next one is possible after 25-Dec-2026, 12:00 PM.',
    );
    expect(text('COMPLAINT_COMMENT_RATE', { retryAfterSeconds: 1800 })).toBe(
      'Too many comments. Try again after 24-Dec-2026, 12:00 PM.',
    );
    // B-076: the refusal of a step that would send one message too many
    expect(text('COMPLAINT_UPDATE_RATE', { retryAfterSeconds: 1800 })).toBe(
      'Too many updates on this complaint in a short time. Please try again after 24-Dec-2026, 12:00 PM.',
    );
    expect(text('COMPLAINT_REOPEN_LIMIT', {}, 1042)).toBe(
      'You have reopened this complaint twice. If the problem is still there, raise a new complaint and name C-1042.',
    );
    expect(text('COMPLAINT_REOPEN_LIMIT')).toBe('server');
    expect(text('COMPLAINT_CHANGED')).toBe('This complaint was changed by someone else. Please open it again.');
    expect(describeComplaintError(new TypeError('x'), t)).toBe(t('errors.UNKNOWN_ERROR'));
  });

  it.each(['en', 'hi', 'mr'])('a full complaint names no number in %s (B-077)', (lang) => {
    const own = createI18n(lang).t;
    for (const code of ['COMPLAINT_COMMENT_LIMIT', 'COMPLAINT_PHOTO_LIMIT']) {
      const words = describeComplaintError(error(409, code), own);
      expect(words).not.toBe('server');
      expect(words).not.toMatch(/\p{Nd}/u);
    }
  });

  it('knows which refusal means what', () => {
    expect(isComplaintsNotLinked(error(403, 'COMPLAINTS_NOT_LINKED'))).toBe(true);
    expect(isComplaintsNotLinked(error(403, 'FORBIDDEN'))).toBe(false);
    for (const code of ['COMPLAINT_CHANGED', 'COMPLAINT_STEP_NOT_POSSIBLE', 'COMPLAINT_CLOSED'])
      expect(isComplaintChanged(error(409, code))).toBe(true);
    expect(isComplaintChanged(error(409, 'COMPLAINT_COMMENT_RATE'))).toBe(false);
    expect(isComplaintAlreadySaved(error(409, 'COMPLAINT_ALREADY_SAVED'))).toBe(true);
  });

  it('the text at a field and at a photo', () => {
    expect(complaintFieldText('title', 'validation.size', t)).toBe('Write 3 to 120 characters');
    expect(complaintFieldText('place', 'validation.size', t)).toBe('Write at most 80 characters');
    expect(complaintFieldText('flatId', 'validation.complaint.flat', t)).toBe(
      'Choose one of the flats you are linked to now',
    );
    expect(complaintFieldText('category', 'something.new', t)).toBe('This value is not valid');
    const only = 'Only photos (JPEG or PNG) can be attached to a complaint.';
    expect(complaintPhotoProblem('TYPE', t)).toBe(only);
    expect(complaintPhotoProblem(error(422, 'FILE_REFUSED', { reason: 'TYPE' }), t)).toBe(only);
    expect(complaintPhotoProblem(error(503, 'FILE_STORAGE_UNAVAILABLE'), t)).toBe(
      'Photos cannot be saved right now. Send the complaint without photos or try again.',
    );
    expect(complaintPhotoProblem('TOO_LARGE', t)).toBeUndefined();
  });
});
