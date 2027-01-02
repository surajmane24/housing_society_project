import type { ResidentComplaint as Complaint } from '@hsp/shared/api';
import { fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { watchAlerts } from '@/test/alerts';
import { resetPhone } from '@/test/phonePhotos';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, problem } from '@/test/server';
import { ComplaintScreen } from './ComplaintScreen';
import { COMPLAINT_ID, entry, HOSTILE, mine, MINE_URL, resident, resolved } from './complaintTestData';

jest.mock('expo-image-picker', () => jest.requireActual('@/test/phonePhotos').picker);
jest.mock('expo-image-manipulator', () => jest.requireActual('@/test/phonePhotos').manipulator);
jest.mock('expo-file-system', () => jest.requireActual('@/test/phonePhotos').fileSystem);
const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush }) }));

type Routes = Record<string, (r: Request) => Response | Promise<Response>>;
let alerts: ReturnType<typeof watchAlerts>;
beforeEach(() => {
  resetPhone();
  mockPush.mockClear();
  alerts = watchAlerts();
});

async function open(answer: () => Response, routes: Routes = {}) {
  const s = fakeServer({
    'GET /api/v1/me': () => json(resident),
    [`GET ${MINE_URL}`]: answer,
    'POST /api/v1/complaint-photos': () => json({ id: 'p9', kind: 'JPEG', width: 4, height: 3 }, 201),
    ...routes,
  });
  await renderApp(<ComplaintScreen id={COMPLAINT_ID} />, { fetch: s.fetch });
  return s;
}
type Server = Awaited<ReturnType<typeof open>>;
const calls = (s: Server, path: string) => s.calls.filter((c) => c.key === `POST ${MINE_URL}${path}`);
const bodies = (s: Server, path: string) => calls(s, path).map((c) => c.body);
const keys = (s: Server, path: string) => calls(s, path).map((c) => c.headers.get('Idempotency-Key'));
const press = async (id: string) => fireEvent.press(await screen.findByTestId(id));
const type = (id: string, value: string) => fireEvent.changeText(screen.getByTestId(id), value);
const off = (id: string) => (screen.getByTestId(id).props.accessibilityState as { disabled?: boolean }).disabled;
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
const loaded = () => screen.findByTestId('resident-view');

describe('one complaint for the person who raised it, on the phone (S-57; F-009 AC-4.3)', () => {
  it('shows number, title, status, category, about, description and history, all as typed (AC-2.5)', async () => {
    await open(() =>
      json(
        mine({
          title: 'Tap <b>x</b>',
          description: HOSTILE,
          reopenedTimes: 2,
          status: 'IN_PROGRESS',
          timeline: [
            entry('e1', 'RAISED'),
            entry('e2', 'COMMENT', { by: 'COMMITTEE', text: '**We** come [today](http://example.test)' }),
            entry('e6', 'AUTO_CLOSED', { by: 'SYSTEM' }),
          ],
        }),
      ),
    );
    await loaded();
    expect(screen.getByTestId('complaint-title').props.children).toBe('Tap <b>x</b>');
    expect(screen.getByTestId('complaint-status').props.children).toBe('In progress');
    expect(screen.getByTestId('complaint-description').props.children).toBe(HOSTILE);
    for (const text of ['C-1042', 'Water supply and plumbing', 'A-302', 'Reopened 2 times'])
      expect(screen.getByText(text)).toBeTruthy();
    const lines = within(screen.getByTestId('complaint-history')).getAllByTestId('history-line');
    expect(lines).toHaveLength(3);
    expect(within(lines[0]!).getByText('You')).toBeTruthy();
    expect(within(lines[0]!).getByText('Complaint raised')).toBeTruthy();
    expect(within(lines[1]!).getByText('Committee')).toBeTruthy();
    expect(within(lines[1]!).getByText('**We** come [today](http://example.test)')).toBeTruthy();
    expect(within(lines[2]!).getByText('HSP')).toBeTruthy();
    expect(within(lines[2]!).getByText('Closed (closed automatically)')).toBeTruthy();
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
    const s = await open(() => json(leaked));
    await loaded();
    expect(screen.queryByText(/SECRET|7777|Past target|Solve by|Assigned|Internal note|24-Dec-2026/)).toBeNull();
    expect(s.calls.map((c) => c.key).filter((k) => k.includes('/api/v1/complaints'))).toEqual([]);
  });

  it('places of texts and photos that are gone (AC-11.1, 11.2, 15.5)', async () => {
    await open(() =>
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
    expect(screen.getByText('Common area (Removed by the committee on 21-Dec-2026)')).toBeTruthy(); // B-074
    expect(screen.getAllByTestId('photo-gone')).toHaveLength(2);
    expect(screen.getByText('Photo removed')).toBeTruthy();
    expect(screen.getByText('Photo deleted 12 months after closing')).toBeTruthy();
  });

  it('a photo is loaded through the complaint; one that cannot be loaded leaves the rest readable (AC-3.11)', async () => {
    const s = await open(() => json(mine({ photos: [photo({}), photo({ id: 'p2', place: 2 })] as never })), {
      [`GET ${MINE_URL}/photos/p1`]: () => new Response(new Blob(['x'])),
      [`GET ${MINE_URL}/photos/p2`]: () => problem(503, 'FILE_STORAGE_UNAVAILABLE'),
    });
    expect(await screen.findByText('This photo cannot be shown right now')).toBeTruthy();
    expect(await screen.findByLabelText('Enlarge Photo 1 of the complaint')).toBeTruthy();
    expect(screen.getByTestId('complaint-description')).toBeTruthy();
    expect(s.count(`GET ${MINE_URL}/photos/p1`)).toBe(1);
  });

  it('own photos can be taken back after a question, photos of the committee never (AC-11.3)', async () => {
    let c = mine({ photos: [photo({}), photo({ id: 'p2', place: 2, mine: false })] as never });
    const s = await open(() => json(c), {
      [`DELETE ${MINE_URL}/photos/p1`]: () => {
        c = mine({ photos: [photo({ id: null, kind: null, state: 'REMOVED' })] as never });
        return new Response(null, { status: 204 });
      },
    });
    await press('take-back-p1');
    expect(screen.queryByTestId('take-back-p2')).toBeNull();
    expect(s.count(`DELETE ${MINE_URL}/photos/p1`)).toBe(0);
    await alerts.answer('Remove photo');
    expect(await screen.findByText('Photo removed')).toBeTruthy();
    expect(s.count(`DELETE ${MINE_URL}/photos/p1`)).toBe(1);
  });

  it('nothing to take back on a closed complaint', async () => {
    await open(() =>
      json(mine({ status: 'CLOSED', closedHow: 'CONFIRMED', actions: {}, photos: [photo({})] as never })),
    );
    await loaded();
    expect(screen.queryByTestId('take-back-p1')).toBeNull();
  });

  it.each([404, 403])('refused with %i: "no longer available", whatever the reason (AC-5.12)', async (status) => {
    await open(() => problem(status, status === 404 ? 'NOT_FOUND' : 'COMPLAINTS_NOT_LINKED'));
    expect((await screen.findByTestId('complaint-gone')).props.children).toBe('This is no longer available');
    await press('complaint-back');
    expect(mockPush).toHaveBeenCalledWith('/my-complaints');
  });

  it('a lost connection is not "no longer available", and can be tried again', async () => {
    let broken = true;
    await open(() => {
      if (!broken) return json(mine());
      throw new TypeError('network');
    });
    const retry = await screen.findByTestId('complaint-retry');
    expect(screen.queryByTestId('complaint-gone')).toBeNull();
    broken = false;
    await fireEvent.press(retry);
    await loaded();
  });

  it('the complaint leaves the screen when the access ends while it is open (AC-5.5)', async () => {
    let gone = false;
    await open(() => (gone ? problem(404, 'NOT_FOUND') : json(mine())), {
      [`POST ${MINE_URL}/comments`]: () => problem(404, 'NOT_FOUND'),
    });
    await loaded();
    gone = true;
    await type('comment-text', 'Hello');
    await press('comment-send');
    expect(await screen.findByTestId('complaint-gone')).toBeTruthy();
    expect(screen.queryByTestId('resident-view')).toBeNull();
  });
});

describe('the buttons follow the actions of the server (F-009 US-9, US-12)', () => {
  const BUTTONS = ['step-confirm', 'step-not-solved', 'step-withdraw', 'step-rate', 'comment-send'];
  it.each([
    ['Open', mine(), ['step-withdraw', 'comment-send']],
    ['Resolved', resolved(), ['step-confirm', 'step-not-solved', 'comment-send']],
    [
      'closed and not rated',
      mine({ status: 'CLOSED', closedHow: 'CONFIRMED', actions: { rate: true } }),
      ['step-rate'],
    ],
    ['closed and rated', mine({ status: 'CLOSED', closedHow: 'CONFIRMED', actions: {} }), []],
    // the status alone never makes a button
    ['Open without any action', mine({ actions: {} }), []],
  ])('%s', async (_name, complaint, expected) => {
    await open(() => json(complaint));
    await loaded();
    expect(BUTTONS.filter((id) => screen.queryByTestId(id))).toEqual(expected);
  });

  it('asks whether it is solved and until when (AC-9.1)', async () => {
    await open(() => json(resolved()));
    expect((await screen.findByTestId('complaint-question')).props.children).toBe(
      'The committee marked this as solved on 22-Dec-2026. Is it solved? If you do not answer by 29-Dec-2026, 12:00 PM, it is closed automatically.',
    );
    expect(screen.queryByTestId('reopen-limit')).toBeNull();
  });

  it('confirms with the status version and a rating; words need stars (AC-9.2, 12.1)', async () => {
    let c = resolved();
    const s = await open(() => json(c), {
      [`POST ${MINE_URL}/confirm`]: () => {
        c = mine({
          status: 'CLOSED',
          closedHow: 'CONFIRMED',
          actions: {},
          rating: { stars: 4, text: 'good <i>work</i>', ratedAt: '2026-12-22T07:30:00Z' } as never,
        });
        return json(c);
      },
    });
    await press('step-confirm');
    expect(screen.getByText(/The committee can see your name with the rating/)).toBeTruthy();
    await type('rating-text', 'only words');
    await press('step-confirm-send');
    expect(await screen.findByText('This field is required')).toBeTruthy();
    expect(bodies(s, '/confirm')).toEqual([]);
    await press('star-4');
    await press('step-confirm-send');
    expect(await screen.findByText('Closed (confirmed by the resident)')).toBeTruthy();
    expect(bodies(s, '/confirm')).toEqual([{ statusVersion: 6, rating: { stars: 4, text: 'only words' } }]);
    expect(within(screen.getByTestId('complaint-rating')).getByText('good <i>work</i>')).toBeTruthy();
    expect(screen.queryByTestId('step-confirm-panel')).toBeNull();
  });

  it('confirms without a rating', async () => {
    const s = await open(() => json(resolved()), { [`POST ${MINE_URL}/confirm`]: () => json(resolved()) });
    await press('step-confirm');
    await press('step-confirm-send');
    await waitFor(() => expect(bodies(s, '/confirm')).toEqual([{ statusVersion: 6 }]));
  });

  it('"No, it is not solved" needs a reason of 5 to 500 characters (AC-9.3)', async () => {
    const s = await open(() => json(resolved()), {
      [`POST ${MINE_URL}/not-solved`]: () => json(mine({ status: 'IN_PROGRESS', reopenedTimes: 1 })),
    });
    await press('step-not-solved');
    for (const [typed, message] of [
      ['', 'This field is required'],
      ['wet ', 'Write 5 to 500 characters'],
      ['Still\u200bwet', 'This text contains characters that are not allowed'],
    ] as const) {
      await type('step-not-solved-text', typed);
      await press('step-not-solved-send');
      expect(await screen.findByText(message)).toBeTruthy();
    }
    expect(bodies(s, '/not-solved')).toEqual([]);
    await type('step-not-solved-text', ' Still wet ');
    await press('step-not-solved-send');
    await waitFor(() => expect(bodies(s, '/not-solved')).toEqual([{ statusVersion: 6, reason: 'Still wet' }]));
    await waitFor(() => expect(screen.queryByTestId('step-not-solved-panel')).toBeNull());
  });

  it('after two reopenings the text names the complaint for a new one (AC-9.3)', async () => {
    await open(() => json(resolved({ actions: { comment: true, confirm: true } })));
    expect((await screen.findByTestId('reopen-limit')).props.children).toBe(
      'You have reopened this complaint twice. If the problem is still there, raise a new complaint and name C-1042.',
    );
    expect(screen.queryByTestId('step-not-solved')).toBeNull();
  });

  it('withdraws after a question, also without a reason (AC-9.4)', async () => {
    const s = await open(() => json(mine()), {
      [`POST ${MINE_URL}/withdraw`]: () => json(mine({ status: 'CLOSED', closedHow: 'WITHDRAWN', actions: {} })),
    });
    await press('step-withdraw');
    expect(bodies(s, '/withdraw')).toEqual([]);
    await press('step-withdraw-send');
    await waitFor(() => expect(bodies(s, '/withdraw')).toEqual([{ statusVersion: 4 }]));
  });

  it('rates later, with stars that are needed then (AC-12.3)', async () => {
    const s = await open(() => json(mine({ status: 'CLOSED', closedHow: 'AUTO', actions: { rate: true } })), {
      [`POST ${MINE_URL}/rating`]: () => json(mine({ status: 'CLOSED', closedHow: 'AUTO', actions: {} })),
    });
    await press('step-rate');
    await press('step-rate-send');
    expect(await screen.findByText('This field is required')).toBeTruthy();
    await fireEvent.press(screen.getByLabelText('1 star'));
    await press('step-rate-send');
    await waitFor(() => expect(bodies(s, '/rating')).toEqual([{ stars: 1 }]));
  });

  it('"changed by someone else" keeps the text and does not send again unseen; opened again it sends the new version (AC-8.7)', async () => {
    let c = resolved();
    const s = await open(() => json(c), {
      [`POST ${MINE_URL}/not-solved`]: () => {
        if (c.statusVersion !== 6) return json(mine({ status: 'IN_PROGRESS' }));
        c = resolved({ statusVersion: 9 });
        return problem(409, 'COMPLAINT_CHANGED');
      },
    });
    await press('step-not-solved');
    await type('step-not-solved-text', 'Still wet');
    await press('step-not-solved-send');
    expect(
      await screen.findByText(/This complaint was changed by someone else\..*The status is now: Resolved\./),
    ).toBeTruthy();
    expect(screen.getByTestId('step-not-solved-text').props.value).toBe('Still wet');
    expect(off('step-not-solved-send')).toBe(true);
    await press('step-not-solved-back');
    await press('step-not-solved');
    expect(screen.getByTestId('step-not-solved-text').props.value).toBe('Still wet');
    await press('step-not-solved-send');
    await waitFor(() =>
      expect(bodies(s, '/not-solved')).toEqual([
        { statusVersion: 6, reason: 'Still wet' },
        { statusVersion: 9, reason: 'Still wet' },
      ]),
    );
    expect(new Set(keys(s, '/not-solved')).size).toBe(2);
  });

  it('a step that is not possible any more disappears, but not while it is open', async () => {
    let c = mine();
    await open(() => json(c), {
      [`POST ${MINE_URL}/withdraw`]: () => {
        c = resolved();
        return problem(409, 'COMPLAINT_CHANGED');
      },
    });
    await press('step-withdraw');
    await press('step-withdraw-send');
    await screen.findByText(/The status is now: Resolved\./);
    expect(screen.getByTestId('step-withdraw-panel')).toBeTruthy();
    await press('step-withdraw-back');
    expect(screen.queryByTestId('step-withdraw')).toBeNull();
    expect(screen.getByTestId('step-confirm')).toBeTruthy();
  });
});

describe('comments of the raiser on the phone (F-009 AC-10.1, 10.2)', () => {
  it('are sent with photos, and the box is empty and ready afterwards', async () => {
    const s = await open(() => json(mine()), { [`POST ${MINE_URL}/comments`]: () => json(mine()) });
    await loaded();
    expect(screen.getByText('JPEG or PNG · up to 2 · 5 MB each')).toBeTruthy();
    expect(screen.getByTestId('comment-photos-privacy')).toBeTruthy();
    await type('comment-text', ' It is <b>worse</b>\nnow ');
    await press('comment-photos-add');
    await alerts.answer('Take a photo');
    await screen.findByTestId('comment-photos-item-1');
    await waitFor(() => expect(off('comment-send')).toBe(false));
    await press('comment-send');
    expect(await screen.findByText('Your comment was sent.')).toBeTruthy();
    expect(bodies(s, '/comments')).toEqual([{ text: 'It is <b>worse</b>\nnow', photoIds: ['p9'] }]);
    expect(screen.getByTestId('comment-text').props.value).toBe('');
    expect(screen.queryByTestId('comment-photos-item-1')).toBeNull();
    // the photo now belongs to the comment: it is not taken back
    expect(s.calls.filter((c) => c.key.startsWith('DELETE'))).toEqual([]);
  });

  it('an empty comment or one with a failed photo is not sent (AC-3.9)', async () => {
    const s = await open(() => json(mine()), {
      'POST /api/v1/complaint-photos': () => problem(503, 'FILE_STORAGE_UNAVAILABLE'),
    });
    await press('comment-send');
    expect(await screen.findByText('This field is required')).toBeTruthy();
    await type('comment-text', 'With a photo');
    await press('comment-photos-add');
    await alerts.answer('Choose from gallery');
    await screen.findByTestId('comment-photos-retry-1');
    await press('comment-send');
    expect(await screen.findByText('This file was not uploaded. Remove it or choose it again.')).toBeTruthy();
    expect(bodies(s, '/comments')).toEqual([]);
  });

  it('closed meanwhile: the text stays readable and cannot be sent (AC-10.6)', async () => {
    let c = mine();
    await open(() => json(c), {
      [`POST ${MINE_URL}/comments`]: () => {
        c = mine({ status: 'CLOSED', closedHow: 'AUTO', actions: {} });
        return problem(409, 'COMPLAINT_CLOSED');
      },
    });
    await loaded();
    await type('comment-text', 'One more thing');
    await press('comment-send');
    expect(await screen.findByText('This complaint is closed.')).toBeTruthy();
    expect(screen.getByTestId('comment-text').props.value).toBe('One more thing');
    // the message stands there from the refused send on; the box closes with the complaint that is read again after it
    await waitFor(() => expect(off('comment-send')).toBe(true));
  });

  it('keeps the key for a second try after a lost answer', async () => {
    let broken = true;
    const s = await open(() => json(mine()), {
      [`POST ${MINE_URL}/comments`]: () => {
        if (!broken) return json(mine());
        broken = false;
        throw new TypeError('network');
      },
    });
    await loaded();
    await type('comment-text', 'Hello');
    await press('comment-send');
    expect(await screen.findByText(/The server cannot be reached/)).toBeTruthy();
    await press('comment-send');
    await screen.findByText('Your comment was sent.');
    const sent = keys(s, '/comments');
    expect(sent).toHaveLength(2);
    expect(sent[1]).toBe(sent[0]);
  });
});
