import type { ResidentComplaint as Complaint } from '@hsp/shared/api';
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { ComplaintScreen } from './ComplaintScreen';
import { COMPLAINT_ID, entry, HOSTILE, mine, MINE_URL, photoFile, resident, resolved } from './complaintTestData';

const { shrinkImage } = vi.hoisted(() => ({ shrinkImage: vi.fn() }));
vi.mock('@/components/files/shrinkImage', () => ({ shrinkImage }));
beforeEach(() =>
  shrinkImage.mockReset().mockImplementation(async (file: File) => ({ blob: file, preview: null, problem: null })),
);

type Routes = Record<string, (r: Request) => Response | Promise<Response>>;
function open(answer: () => Response, routes: Routes = {}) {
  const s = fakeServer({
    'GET /api/v1/me': () => json(resident),
    [`GET ${MINE_URL}`]: answer,
    'POST /api/v1/complaint-photos': () => json({ id: 'p9', kind: 'JPEG', width: 4, height: 3 }, 201),
    ...routes,
  });
  renderApp(<ComplaintScreen id={COMPLAINT_ID} />, { fetch: s.fetch });
  return s;
}
type Server = ReturnType<typeof open>;
const bodies = (s: Server, path: string) =>
  s.calls.filter((c) => c.key === `POST ${MINE_URL}${path}`).map((c) => c.body);
const keys = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls.flatMap(([r]) => r.headers.get('Idempotency-Key') ?? []);
const press = async (name: string) => userEvent.click(await screen.findByRole('button', { name }));
const inDialog = () => within(screen.getByRole('alertdialog'));
const type = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } });
const photo = (over: object) => ({
  id: 'p1',
  place: 1,
  kind: 'JPEG',
  width: 4,
  height: 3,
  state: 'THERE',
  mine: true,
  ...over,
});
const REASON = 'What is still wrong? (5 to 500 characters)';

describe('one complaint for the person who raised it (S-57; F-009 AC-4.3)', () => {
  it('shows number, title, status, category, about, description and history, all as typed (AC-2.5)', async () => {
    open(() =>
      json(
        mine({
          title: 'Tap <b>x</b>',
          description: HOSTILE,
          reopenedTimes: 2,
          status: 'IN_PROGRESS',
          timeline: [
            entry('e1', 'RAISED'),
            entry('e2', 'COMMENT', { by: 'COMMITTEE', text: '**We** come [today](http://example.test)' }),
            entry('e3', 'REOPENED_BY_RAISER', { text: 'Still wet' }),
            entry('e4', 'RESOLVED', { by: 'COMMITTEE', text: 'Pipe changed' }),
            entry('e5', 'REOPENED_BY_HANDLER', { by: 'COMMITTEE', text: 'By mistake' }),
            entry('e6', 'AUTO_CLOSED', { by: 'SYSTEM' }),
          ],
        }),
      ),
    );
    expect(await screen.findByTestId('complaint-title')).toHaveTextContent('C-1042 Tap <b>x</b>');
    expect(screen.getByTestId('complaint-status')).toHaveTextContent('In progress');
    expect(screen.getByText('Reopened 2 times')).toBeInTheDocument();
    const description = screen.getByTestId('complaint-description');
    expect(description.textContent).toBe(HOSTILE);
    expect(description.innerHTML).not.toMatch(/<(b|img|a)\b/);
    const lines = within(screen.getByTestId('complaint-history')).getAllByRole('listitem');
    expect(lines.map((l) => l.textContent)).toEqual([
      'You · Complaint raised20-Dec-2026, 12:00 PM',
      'Committee · Comment20-Dec-2026, 12:00 PM**We** come [today](http://example.test)',
      'You · Not solved: opened again by the resident20-Dec-2026, 12:00 PMStill wet',
      'Committee · Marked as solved20-Dec-2026, 12:00 PMPipe changed',
      'Committee · Opened again by the committee20-Dec-2026, 12:00 PMBy mistake',
      'HSP · Closed (closed automatically)20-Dec-2026, 12:00 PM',
    ]);
  });

  it('asks only the address of the raiser, and shows nothing of a field that has no place in its type (AC-4.4)', async () => {
    // even if a server sent more, nothing of it would appear
    const leaked = {
      ...mine(),
      assignee: { memberId: 'm', name: 'SECRET' },
      workGivenTo: 'SECRET',
      noteCount: 7777,
      raiser: { name: 'SECRET' },
      pastTarget: true,
      solveBy: '2026-12-24T06:30:00Z',
    } as unknown as Complaint;
    const s = open(() => json(leaked));
    const view = await screen.findByTestId('resident-view');
    expect(view).not.toHaveTextContent(/SECRET|7777|Past target|Solve by|Assigned|Internal note|24-Dec-2026/);
    expect(s.calls.map((c) => c.key).filter((k) => k.includes('/api/v1/complaints'))).toEqual([]);
  });

  it('places of texts and photos that are gone (AC-11.1, 11.2, 15.5)', async () => {
    open(() =>
      json(
        mine({
          title: null as never,
          titleRemovedAt: '2026-12-21T06:30:00Z',
          about: 'COMMON_AREA',
          flatLabel: null as never,
          placeRemovedAt: '2026-12-21T06:30:00Z',
          description: null as never,
          descriptionRemovedAt: '2026-12-21T06:30:00Z',
          photos: [
            photo({ id: null, kind: null, state: 'REMOVED' }),
            photo({ id: null, kind: null, state: 'EXPIRED', place: 2 }),
          ] as never,
          timeline: [entry('e2', 'COMMENT', { textRemovedAt: '2026-12-21T06:30:00Z' })],
        }),
      ),
    );
    expect(await screen.findAllByText('Removed by the committee on 21-Dec-2026')).toHaveLength(3);
    expect(screen.getByText('Common area (Removed by the committee on 21-Dec-2026)')).toBeInTheDocument(); // B-074
    const gone = screen.getAllByTestId('photo-gone');
    expect(gone[0]).toHaveTextContent('Photo 1 of the complaintPhoto removed');
    expect(gone[1]).toHaveTextContent('Photo 2 of the complaintPhoto deleted 12 months after closing');
  });

  it('a photo that cannot be loaded leaves the rest readable (AC-3.11)', async () => {
    open(() => json(mine({ photos: [photo({})] as never })), {
      [`GET ${MINE_URL}/photos/p1`]: () => problem(503, 'FILE_STORAGE_UNAVAILABLE'),
    });
    expect(await screen.findByText('This photo cannot be shown right now')).toBeInTheDocument();
    expect(screen.getByTestId('complaint-description')).toBeInTheDocument();
  });

  it('a photo is loaded through the complaint and has a text for a screen reader', async () => {
    const s = open(() => json(mine({ photos: [photo({})] as never })), {
      [`GET ${MINE_URL}/photos/p1`]: () => new Response(new Blob(['x'])),
    });
    expect(await screen.findByRole('img', { name: 'Photo 1 of the complaint' })).toHaveAttribute(
      'src',
      expect.stringMatching(/^data:image\/jpeg/),
    );
    expect(s.count(`GET ${MINE_URL}/photos/p1`)).toBe(1);
  });

  it('own photos can be taken back while it is not closed, photos of the committee never (AC-11.3)', async () => {
    const photos = [photo({}), photo({ id: 'p2', place: 2, mine: false })] as never;
    let c = mine({ photos });
    const s = open(() => json(c), {
      [`DELETE ${MINE_URL}/photos/p1`]: () => {
        c = mine({ photos: [photo({ id: null, kind: null, state: 'REMOVED' })] as never });
        return new Response(null, { status: 204 });
      },
    });
    await press('Remove photo: Photo 1 of the complaint');
    expect(screen.getAllByRole('button', { name: /^Remove photo/, hidden: true })).toHaveLength(2); // the one at the photo and the one in the question
    await userEvent.click(inDialog().getByRole('button', { name: 'Remove photo' }));
    expect(await screen.findByText('Photo removed')).toBeInTheDocument();
    expect(s.count(`DELETE ${MINE_URL}/photos/p1`)).toBe(1);
    expect(keys(s)[0]).toBeTruthy();
  });

  it('nothing to take back on a closed complaint', async () => {
    open(() => json(mine({ status: 'CLOSED', closedHow: 'CONFIRMED', actions: {}, photos: [photo({})] as never })));
    await screen.findByTestId('resident-view');
    expect(screen.queryByRole('button', { name: /^Remove photo/ })).toBeNull();
  });

  it.each([404, 403])('refused with %i: "no longer available", whatever the reason (AC-5.12)', async (status) => {
    open(() => problem(status, status === 404 ? 'NOT_FOUND' : 'COMPLAINTS_NOT_LINKED'));
    expect(await screen.findByTestId('complaint-gone')).toHaveTextContent('This is no longer available');
    expect(screen.getByRole('link', { name: 'Back to my complaints' })).toHaveAttribute('href', '/my-complaints');
  });

  it('the complaint leaves the page when the access ends while it is open (AC-5.5)', async () => {
    let gone = false;
    open(() => (gone ? problem(404, 'NOT_FOUND') : json(mine())), {
      [`POST ${MINE_URL}/comments`]: () => problem(404, 'NOT_FOUND'),
    });
    await screen.findByTestId('resident-view');
    gone = true;
    type('Comment', 'Hello');
    await press('Send comment');
    expect(await screen.findByTestId('complaint-gone')).toBeInTheDocument();
    expect(screen.queryByTestId('resident-view')).toBeNull();
  });
});

describe('the buttons follow the actions of the server (F-009 US-9, US-12)', () => {
  const BUTTONS = ['Yes, it is solved', 'No, it is not solved', 'Withdraw', 'Rate', 'Send comment'];
  it.each([
    ['Open', mine(), ['Withdraw', 'Send comment']],
    ['Resolved', resolved(), ['Yes, it is solved', 'No, it is not solved', 'Send comment']],
    ['closed and not rated', mine({ status: 'CLOSED', closedHow: 'CONFIRMED', actions: { rate: true } }), ['Rate']],
    ['closed and rated', mine({ status: 'CLOSED', closedHow: 'CONFIRMED', actions: {} }), []],
    // the status alone never makes a button
    ['Open without any action', mine({ actions: {} }), []],
  ])('%s', async (_name, complaint, expected) => {
    open(() => json(complaint));
    await screen.findByTestId('resident-view');
    expect(BUTTONS.filter((name) => screen.queryByRole('button', { name }))).toEqual(expected);
  });

  it('asks whether it is solved and until when (AC-9.1)', async () => {
    open(() => json(resolved()));
    expect(await screen.findByTestId('complaint-question')).toHaveTextContent(
      'The committee marked this as solved on 22-Dec-2026. Is it solved? If you do not answer by 29-Dec-2026, 12:00 PM, it is closed automatically.',
    );
    expect(screen.queryByTestId('reopen-limit')).toBeNull();
  });

  it('confirms with the status version, without a rating or with one (AC-9.2)', async () => {
    const closed = mine({
      status: 'CLOSED',
      closedHow: 'CONFIRMED',
      actions: {},
      rating: { stars: 4, text: 'good <i>work</i>', ratedAt: '2026-12-22T07:30:00Z' } as never,
    });
    let c = resolved();
    const s = open(() => json(c), { [`POST ${MINE_URL}/confirm`]: () => json((c = closed)) });
    await press('Yes, it is solved');
    expect(inDialog().getByText(/The committee can see your name with the rating/)).toBeInTheDocument();
    type('Your words (you may leave it empty, at most 500 characters)', 'only words');
    await userEvent.click(inDialog().getByRole('button', { name: 'Yes, it is solved' }));
    expect(await screen.findByText('This field is required')).toBeInTheDocument();
    expect(bodies(s, '/confirm')).toEqual([]);
    await userEvent.click(inDialog().getByRole('radio', { name: '4 stars' }));
    await userEvent.click(inDialog().getByRole('button', { name: 'Yes, it is solved' }));
    expect(await screen.findByText('Closed (confirmed by the resident)')).toBeInTheDocument();
    expect(bodies(s, '/confirm')).toEqual([{ statusVersion: 6, rating: { stars: 4, text: 'only words' } }]);
    expect(screen.getByTestId('complaint-rating')).toHaveTextContent('4 of 5 stars');
    expect(screen.getByTestId('complaint-rating')).toHaveTextContent('good <i>work</i>');
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('confirms without a rating', async () => {
    const s = open(() => json(resolved()), { [`POST ${MINE_URL}/confirm`]: () => json(resolved()) });
    await press('Yes, it is solved');
    await userEvent.click(inDialog().getByRole('button', { name: 'Yes, it is solved' }));
    await waitFor(() => expect(bodies(s, '/confirm')).toEqual([{ statusVersion: 6 }]));
  });

  it('"No, it is not solved" needs a reason of 5 to 500 characters in one line (AC-9.3)', async () => {
    const s = open(() => json(resolved()), {
      [`POST ${MINE_URL}/not-solved`]: () => json(mine({ status: 'IN_PROGRESS', reopenedTimes: 1 })),
    });
    await press('No, it is not solved');
    const go = () => userEvent.click(inDialog().getByRole('button', { name: 'No, it is not solved' }));
    await go();
    expect(await screen.findByText('This field is required')).toBeInTheDocument();
    type(REASON, 'wet ');
    await go();
    expect(await screen.findByText('Write 5 to 500 characters')).toBeInTheDocument();
    type(REASON, 'Still\u200bwet');
    await go();
    expect(await screen.findByText('This text contains characters that are not allowed')).toBeInTheDocument();
    expect(bodies(s, '/not-solved')).toEqual([]);
    type(REASON, ' Still wet ');
    await go();
    await waitFor(() => expect(bodies(s, '/not-solved')).toEqual([{ statusVersion: 6, reason: 'Still wet' }]));
    await waitFor(() => expect(screen.queryByRole('alertdialog')).toBeNull());
  });

  it('after two reopenings the text names the complaint for a new one (AC-9.3)', async () => {
    open(() => json(resolved({ actions: { comment: true, confirm: true } })));
    expect(await screen.findByTestId('reopen-limit')).toHaveTextContent(
      'You have reopened this complaint twice. If the problem is still there, raise a new complaint and name C-1042.',
    );
    expect(screen.queryByRole('button', { name: 'No, it is not solved' })).toBeNull();
  });

  it('withdraws after a question, also without a reason (AC-9.4)', async () => {
    const s = open(() => json(mine()), {
      [`POST ${MINE_URL}/withdraw`]: () => json(mine({ status: 'CLOSED', closedHow: 'WITHDRAWN', actions: {} })),
    });
    await press('Withdraw');
    expect(bodies(s, '/withdraw')).toEqual([]);
    await userEvent.click(inDialog().getByRole('button', { name: 'Withdraw' }));
    await waitFor(() => expect(bodies(s, '/withdraw')).toEqual([{ statusVersion: 4 }]));
  });

  it('rates later, with stars that are needed then (AC-12.3)', async () => {
    const s = open(() => json(mine({ status: 'CLOSED', closedHow: 'AUTO', actions: { rate: true } })), {
      [`POST ${MINE_URL}/rating`]: () => json(mine({ status: 'CLOSED', closedHow: 'AUTO', actions: {} })),
    });
    await press('Rate');
    await userEvent.click(inDialog().getByRole('button', { name: 'Rate' }));
    expect(await screen.findByText('This field is required')).toBeInTheDocument();
    await userEvent.click(inDialog().getByRole('radio', { name: '1 star' }));
    await userEvent.click(inDialog().getByRole('button', { name: 'Rate' }));
    await waitFor(() => expect(bodies(s, '/rating')).toEqual([{ stars: 1 }]));
  });

  it('"changed by someone else" keeps the text, shows the new status and does not send again unseen (AC-8.7)', async () => {
    let c = mine();
    const s = open(() => json(c), {
      [`POST ${MINE_URL}/withdraw`]: () => {
        c = resolved();
        return problem(409, 'COMPLAINT_CHANGED');
      },
    });
    const LABEL = 'Reason (you may leave it empty, at most 200 characters)';
    await press('Withdraw');
    type(LABEL, 'It stopped');
    await userEvent.click(inDialog().getByRole('button', { name: 'Withdraw' }));
    expect(
      await screen.findByText('This complaint was changed by someone else. Please open it again.'),
    ).toBeInTheDocument();
    expect(screen.getByText('The status is now: Resolved.')).toBeInTheDocument();
    expect(screen.getByLabelText(LABEL)).toHaveValue('It stopped');
    expect(inDialog().getByRole('button', { name: 'Withdraw' })).toBeDisabled();
    await userEvent.click(inDialog().getByRole('button', { name: 'Go back' }));
    expect(screen.queryByRole('button', { name: 'Withdraw' })).toBeNull();
    expect(screen.getByRole('button', { name: 'Yes, it is solved' })).toBeInTheDocument();
    expect(bodies(s, '/withdraw')).toHaveLength(1);
  });

  it('opened again after a change it sends the new version and a new key, and the text is still there', async () => {
    let c = resolved();
    const s = open(() => json(c), {
      [`POST ${MINE_URL}/not-solved`]: () => {
        if (c.statusVersion !== 6) return json(mine({ status: 'IN_PROGRESS' }));
        c = resolved({ statusVersion: 9 });
        return problem(409, 'COMPLAINT_CHANGED');
      },
    });
    await press('No, it is not solved');
    type(REASON, 'Still wet');
    await userEvent.click(inDialog().getByRole('button', { name: 'No, it is not solved' }));
    await screen.findByText('The status is now: Resolved.');
    await userEvent.click(inDialog().getByRole('button', { name: 'Go back' }));
    await press('No, it is not solved');
    expect(screen.getByLabelText(REASON)).toHaveValue('Still wet');
    await userEvent.click(inDialog().getByRole('button', { name: 'No, it is not solved' }));
    await waitFor(() =>
      expect(bodies(s, '/not-solved')).toEqual([
        { statusVersion: 6, reason: 'Still wet' },
        { statusVersion: 9, reason: 'Still wet' },
      ]),
    );
    expect(new Set(keys(s)).size).toBe(2);
  });
});

describe('comments of the raiser (F-009 AC-10.1, 10.2)', () => {
  it('are sent with up to two photos, and the box is empty and ready afterwards', async () => {
    const s = open(() => json(mine()), { [`POST ${MINE_URL}/comments`]: () => json(mine()) });
    await screen.findByLabelText('Comment');
    expect(screen.getByText('JPEG or PNG · up to 2 · 5 MB each')).toBeInTheDocument();
    expect(screen.getByTestId('photo-privacy')).toHaveTextContent(/^Do not add photos of other people/);
    type('Comment', ' It is <b>worse</b>\nnow ');
    fireEvent.change(screen.getByLabelText('Add photos'), { target: { files: [photoFile()] } });
    await screen.findByRole('button', { name: 'Remove Picture 1' });
    await waitFor(() => expect(screen.getByRole('button', { name: 'Send comment' })).toBeEnabled());
    await press('Send comment');
    expect(await screen.findByText('Your comment was sent.')).toBeInTheDocument();
    expect(bodies(s, '/comments')).toEqual([{ text: 'It is <b>worse</b>\nnow', photoIds: ['p9'] }]);
    expect(screen.getByLabelText('Comment')).toHaveValue('');
    expect(screen.getByLabelText('Comment')).toHaveFocus();
    expect(screen.queryByTestId('upload-items')).toBeNull();
    // the photo now belongs to the comment: it is not taken back
    expect(s.calls.filter((c) => c.key.startsWith('DELETE'))).toEqual([]);
  });

  it('an empty comment or one with a failed photo is not sent (AC-3.9)', async () => {
    const s = open(() => json(mine()));
    await press('Send comment');
    expect(await screen.findByText('This field is required')).toBeInTheDocument();
    type('Comment', 'With a photo');
    fireEvent.change(screen.getByLabelText('Add photos'), { target: { files: [new File(['GIF89a'], 'x.jpg')] } });
    await screen.findByText('Only photos (JPEG or PNG) can be attached to a complaint.');
    await press('Send comment');
    expect(await screen.findByText('This file was not uploaded. Remove it or choose it again.')).toBeInTheDocument();
    expect(bodies(s, '/comments')).toEqual([]);
  });

  it('closed meanwhile: the text stays readable and cannot be sent (AC-10.6)', async () => {
    let c = mine();
    open(() => json(c), {
      [`POST ${MINE_URL}/comments`]: () => {
        c = mine({ status: 'CLOSED', closedHow: 'AUTO', actions: {} });
        return problem(409, 'COMPLAINT_CLOSED');
      },
    });
    await screen.findByLabelText('Comment');
    type('Comment', 'One more thing');
    await press('Send comment');
    expect(await screen.findByText('This complaint is closed.')).toBeInTheDocument();
    expect(screen.getByLabelText('Comment')).toHaveValue('One more thing');
    expect(screen.getByRole('button', { name: 'Send comment' })).toBeDisabled();
  });

  it('keeps the key for a second try after a lost answer', async () => {
    let broken = true;
    const s = open(() => json(mine()), {
      [`POST ${MINE_URL}/comments`]: () => {
        if (!broken) return json(mine());
        broken = false;
        throw new TypeError('network');
      },
    });
    await screen.findByLabelText('Comment');
    type('Comment', 'Hello');
    await press('Send comment');
    expect(await screen.findByText(/The server cannot be reached/)).toBeInTheDocument();
    await press('Send comment');
    await screen.findByText('Your comment was sent.');
    expect(keys(s)).toHaveLength(2);
    expect(new Set(keys(s)).size).toBe(1);
  });
});
