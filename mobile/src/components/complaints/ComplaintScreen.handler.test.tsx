import { fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { StyleSheet } from 'react-native';
import { watchAlerts } from '@/test/alerts';
import { resetPhone } from '@/test/phonePhotos';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, problem } from '@/test/server';
import { ComplaintScreen } from './ComplaintScreen';
import {
  ALL,
  both,
  COMPLAINT_ID,
  handled,
  HANDLER_URL,
  handler,
  HOSTILE,
  ME_ID,
  mine,
  MINE_URL,
  PEOPLE,
  resident,
  step,
} from './complaintTestData';

jest.mock('expo-image-picker', () => jest.requireActual('@/test/phonePhotos').picker);
jest.mock('expo-image-manipulator', () => jest.requireActual('@/test/phonePhotos').manipulator);
jest.mock('expo-file-system', () => jest.requireActual('@/test/phonePhotos').fileSystem);
const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush }) }));

type Routes = Record<string, (r: Request) => Response | Promise<Response>>;
let alerts: ReturnType<typeof watchAlerts>;
beforeEach(() => {
  resetPhone();
  alerts = watchAlerts();
});

async function open(answer: () => Response, routes: Routes = {}, me: object = handler) {
  const s = fakeServer({
    'GET /api/v1/me': () => json(me),
    [`GET ${HANDLER_URL}`]: answer,
    [`GET ${ALL}/handlers`]: () => json([PEOPLE.asha, PEOPLE.vijay, PEOPLE.ravi]),
    ...routes,
  });
  await renderApp(<ComplaintScreen id={COMPLAINT_ID} />, { fetch: s.fetch });
  return s;
}
type Server = Awaited<ReturnType<typeof open>>;
const bodies = (s: Server, key: string) => s.calls.filter((c) => c.key === key).map((c) => c.body);
const press = async (id: string) => fireEvent.press(await screen.findByTestId(id));
const type = (id: string, value: string) => fireEvent.changeText(screen.getByTestId(id), value);
const state = (id: string) =>
  screen.getByTestId(id).props.accessibilityState as { disabled?: boolean; checked?: boolean };
const loaded = () => screen.findByTestId('handler-view');
const photo = (over: object) => ({
  id: 'p1',
  place: 1,
  kind: 'JPEG',
  width: 4,
  height: 3,
  state: 'THERE',
  mine: false,
  ...over,
});

describe('one complaint for a handler on the phone (S-57; F-009 AC-6.5)', () => {
  it('shows the raiser with his flats, the assignee, the work and the targets as words (AC-6.6, 7.3, 13.1)', async () => {
    await open(() =>
      json(
        handled({
          description: HOSTILE,
          assignee: PEOPLE.vijay,
          assignedBy: PEOPLE.asha,
          assignedAt: '2026-12-20T07:30:00Z',
          workGivenTo: 'Ramesh, plumber',
          firstAnswerAt: '2026-12-20T08:30:00Z',
          answerMet: true,
          pastTarget: true,
        }),
      ),
    );
    await loaded();
    for (const [row, value] of [
      ['raiser', 'Ravi Shah\nA-302 (Tenant)'],
      ['assignee', 'Vijay Rao'],
      ['assigned-by', 'Asha Patil on 20-Dec-2026, 1:00 PM'],
      ['work', 'Ramesh, plumber'],
      ['answer', '21-Dec-2026, 12:00 PM (met)'],
      ['solve', '24-Dec-2026, 12:00 PM (Past target)'],
    ] as const)
      expect(within(screen.getByTestId(`detail-${row}`)).getByText(value)).toBeTruthy();
    expect(screen.getByTestId('complaint-description').props.children).toBe(HOSTILE);
    expect(screen.queryByTestId('own-complaint')).toBeNull();
    expect(screen.queryByTestId('raiser-mark')).toBeNull();
  });

  it('marks a raiser who left, and an assignee who is none any more (AC-5.6, 7.5)', async () => {
    await open(() =>
      json(handled({ raiser: { ...PEOPLE.ravi, flats: [], mark: 'LEFT_FLAT' }, wasAssignedTo: 'Old Name' })),
    );
    expect((await screen.findByTestId('raiser-mark')).props.children).toBe(
      'The person who raised this no longer lives in this flat',
    );
    expect(screen.getByText('Unassigned (was Old Name)')).toBeTruthy();
  });

  it('the history has the names, and a note and every hidden step say who reads them (AC-10.3)', async () => {
    await open(() =>
      json(
        handled({
          timeline: [
            step('1', 'RAISED', { actor: PEOPLE.ravi }),
            step('2', 'ASSIGNED', { audience: 'HANDLERS', assignee: PEOPLE.vijay }),
            step('4', 'NOTE', { audience: 'HANDLERS', text: 'He is <i>rude</i>' }),
            step('6', 'RESOLVED', { text: 'Pipe changed', targetMet: false }),
          ],
        }),
      ),
    );
    const history = within(await screen.findByTestId('complaint-history'));
    const lines = history.getAllByTestId('history-line').map((l) => within(l));
    expect(lines).toHaveLength(3);
    expect(lines[0]!.getByText('Ravi Shah')).toBeTruthy();
    expect(lines[1]!.getByText('Assigned to Vijay Rao')).toBeTruthy();
    expect(lines[1]!.getByText('Only the committee sees this.')).toBeTruthy();
    expect(lines[2]!.getByText('After the target time')).toBeTruthy();
    const note = within(history.getByTestId('history-note'));
    expect(note.getByText('Internal note: the resident cannot see this')).toBeTruthy();
    expect(note.getByText('He is <i>rude</i>')).toBeTruthy();
  });

  it('has no change of category and no removal of a text or of a photo of somebody else (Q18)', async () => {
    await open(() =>
      json(
        handled({
          actions: { assign: true, start: true, resolve: true, reply: true, changeCategory: true, remove: true },
          photos: [photo({})] as never,
          timeline: [step('5', 'COMMENT', { actor: PEOPLE.ravi, text: 'Hello?' })],
        }),
      ),
    );
    await loaded();
    expect(screen.queryByText(/change category/i)).toBeNull();
    expect(screen.queryByText(/^remove/i)).toBeNull();
    expect(screen.queryByTestId('take-back-p1')).toBeNull();
  });

  it('an own photo can be taken back while the complaint is not closed (AC-11.3)', async () => {
    let c = handled({ photos: [photo({ mine: true })] as never });
    const key = `POST ${HANDLER_URL}/removals`;
    const s = await open(() => json(c), {
      [key]: () => {
        c = handled({ photos: [photo({ id: null, kind: null, state: 'REMOVED' })] as never });
        return json(c);
      },
    });
    await press('take-back-p1');
    await alerts.answer('Remove photo');
    expect(await screen.findByText('Photo removed')).toBeTruthy();
    expect(bodies(s, key)).toEqual([{ target: 'PHOTO', targetId: 'p1' }]);
  });
});

describe('which address is asked (F-009 AC-4.4, 5.9, 6.8)', () => {
  it('a handler asks only the address of handlers, also when he lives here', async () => {
    const s = await open(() => json(handled()), {}, both);
    await loaded();
    expect(s.calls.map((c) => c.key).filter((k) => k.includes('/my-complaints'))).toEqual([]);
  });

  it('refused as a handler: his own complaint opens in the resident view, asked once', async () => {
    const s = await open(() => problem(403, 'FORBIDDEN'), { [`GET ${MINE_URL}`]: () => json(mine()) }, both);
    expect(await screen.findByTestId('resident-view')).toBeTruthy();
    expect(screen.queryByTestId('handler-steps')).toBeNull();
    expect(screen.queryByTestId('entry-box')).toBeNull();
    expect(s.count(`GET ${MINE_URL}`)).toBe(1);
  });

  it('a resident never asks the address of handlers', async () => {
    const s = await open(() => json(handled()), { [`GET ${MINE_URL}`]: () => json(mine()) }, resident);
    await screen.findByTestId('resident-view');
    expect(s.calls.map((c) => c.key).filter((k) => k.includes(ALL))).toEqual([]);
  });
});

describe('the steps of a handler follow the actions of the server (F-009 US-7, US-8)', () => {
  const STEPS = ['step-assign', 'step-start', 'step-resolve'];
  it.each([
    ['all', { assign: true, start: true, resolve: true }, STEPS],
    ['only assign', { assign: true }, ['step-assign']],
    ['none', {}, []],
  ])('%s', async (_name, actions, expected) => {
    await open(() => json(handled({ actions })));
    await loaded();
    expect(STEPS.filter((id) => screen.queryByTestId(id))).toEqual(expected);
  });

  it('assigns to a person, and to me; each with the state version (AC-7.1)', async () => {
    let c = handled();
    const key = `PUT ${HANDLER_URL}/assignee`;
    const s = await open(() => json(c), {
      [key]: () => json((c = handled({ stateVersion: 8, assignee: PEOPLE.vijay }))),
    });
    await press('step-assign');
    await screen.findByTestId('assign-person-m-vijay');
    expect(screen.queryByTestId('unassign')).toBeNull();
    await press('step-assign-send');
    expect(await screen.findByText('This field is required')).toBeTruthy();
    expect(bodies(s, key)).toEqual([]);
    await press('assign-person-m-vijay');
    await press('step-assign-send');
    await waitFor(() => expect(bodies(s, key)).toEqual([{ stateVersion: 7, memberId: 'm-vijay' }]));
    await waitFor(() => expect(screen.queryByTestId('step-assign-panel')).toBeNull());
    await press('step-assign');
    // the assignee is not offered again
    expect(screen.queryByTestId('assign-person-m-vijay')).toBeNull();
    expect(screen.getByTestId('unassign')).toBeTruthy();
    await press('assign-to-me');
    await waitFor(() => expect(bodies(s, key).at(-1)).toEqual({ stateVersion: 8, memberId: ME_ID }));
  });

  it('starts work after a question, with the state version (AC-8.1)', async () => {
    const key = `POST ${HANDLER_URL}/start`;
    const s = await open(() => json(handled()), { [key]: () => json(handled({ status: 'IN_PROGRESS' })) });
    await press('step-start');
    expect(bodies(s, key)).toEqual([]);
    await press('step-start-send');
    await waitFor(() => expect(bodies(s, key)).toEqual([{ stateVersion: 7 }]));
  });

  it('resolves with a note that is needed and that the resident reads (AC-8.2)', async () => {
    const key = `POST ${HANDLER_URL}/resolve`;
    const s = await open(() => json(handled()), { [key]: () => json(handled({ status: 'RESOLVED' })) });
    await press('step-resolve');
    expect(screen.getByText('What was done? The resident reads this. (5 to 1,000 characters)')).toBeTruthy();
    await type('step-resolve-text', 'ok');
    await press('step-resolve-send');
    expect(await screen.findByText('Write 5 to 1,000 characters')).toBeTruthy();
    expect(bodies(s, key)).toEqual([]);
    await type('step-resolve-text', 'Pipe changed.\nTap tested.');
    await press('step-resolve-send');
    await waitFor(() => expect(bodies(s, key)).toEqual([{ stateVersion: 7, note: 'Pipe changed.\nTap tested.' }]));
  });

  it('"changed by someone else" keeps the note and shows the new status (AC-8.7)', async () => {
    let c = handled();
    const key = `POST ${HANDLER_URL}/resolve`;
    const s = await open(() => json(c), {
      [key]: () => {
        c = handled({ status: 'CLOSED', closedHow: 'WITHDRAWN', stateVersion: 8, actions: {} });
        return problem(409, 'COMPLAINT_CHANGED');
      },
    });
    await press('step-resolve');
    await type('step-resolve-text', 'Pipe changed');
    await press('step-resolve-send');
    expect(await screen.findByText(/changed by someone else\..*The status is now: Closed/)).toBeTruthy();
    expect(screen.getByTestId('step-resolve-text').props.value).toBe('Pipe changed');
    expect(state('step-resolve-send').disabled).toBe(true);
    expect(bodies(s, key)).toHaveLength(1);
  });
});

describe('where a handler writes on the phone (F-009 AC-10.3, 10.4)', () => {
  const ENTRIES = `POST ${HANDLER_URL}/entries`;
  const border = () => StyleSheet.flatten(screen.getByTestId('entry-box').props.style as object);

  it('starts as "Internal note": the choice, the hint, the button and the look say so', async () => {
    const s = await open(() => json(handled()), { [ENTRIES]: () => json(handled()) });
    await loaded();
    expect(state('entry-NOTE').checked).toBe(true);
    expect(state('entry-REPLY').checked).toBe(false);
    expect(screen.getAllByText('Internal note: the resident cannot see this')).toHaveLength(2);
    expect(screen.getByText('Save note')).toBeTruthy();
    expect(screen.queryByText('Send to the resident')).toBeNull();
    expect(border()).toMatchObject({ borderStyle: 'dashed' });
    await type('entry-text', 'Call the <b>plumber</b>');
    await press('entry-send');
    expect(await screen.findByText('The internal note was saved.')).toBeTruthy();
    expect(bodies(s, ENTRIES)).toEqual([{ kind: 'NOTE', text: 'Call the <b>plumber</b>', photoIds: [] }]);
  });

  it('a reply looks different and says "Send to the resident"; the next text is a note again', async () => {
    const s = await open(() => json(handled()), { [ENTRIES]: () => json(handled()) });
    await press('entry-REPLY');
    expect(border()).toMatchObject({ borderStyle: 'solid' });
    expect(screen.getByText('Text for the resident')).toBeTruthy();
    expect(screen.getAllByText('The resident reads this and gets a message.')).toHaveLength(2);
    expect(screen.getByText('Send to the resident')).toBeTruthy();
    expect(screen.queryByText('Save note')).toBeNull();
    await type('entry-text', 'We come today');
    await press('entry-send');
    expect(await screen.findByText('Your reply was sent to the resident.')).toBeTruthy();
    expect(state('entry-NOTE').checked).toBe(true);
    await type('entry-text', 'He was angry');
    await press('entry-send');
    await screen.findByText('The internal note was saved.');
    expect(bodies(s, ENTRIES)).toEqual([
      { kind: 'REPLY', text: 'We come today', photoIds: [] },
      { kind: 'NOTE', text: 'He was angry', photoIds: [] },
    ]);
  });

  it('a refusal keeps the text and the choice', async () => {
    await open(() => json(handled()), {
      [ENTRIES]: () => problem(409, 'COMPLAINT_COMMENT_RATE', { retryAfterSeconds: 60 }),
    });
    await loaded();
    await type('entry-text', 'Hello');
    await press('entry-REPLY');
    expect(screen.getByTestId('entry-text').props.value).toBe('Hello');
    await press('entry-send');
    expect(await screen.findByText(/^Too many comments\. Try again after /)).toBeTruthy();
    expect(state('entry-REPLY').checked).toBe(true);
    expect(screen.getByTestId('entry-text').props.value).toBe('Hello');
  });

  it('one step with a message too many is refused and keeps the note (B-076)', async () => {
    await open(() => json(handled()), {
      [`POST ${HANDLER_URL}/resolve`]: () => problem(429, 'COMPLAINT_UPDATE_RATE', { retryAfterSeconds: 60 }),
    });
    await press('step-resolve');
    await type('step-resolve-text', 'Pipe changed.');
    await press('step-resolve-send');
    expect(await screen.findByText(/^Too many updates on this complaint in a short time\./)).toBeTruthy();
    expect(screen.getByTestId('step-resolve-text').props.value).toBe('Pipe changed.');
  });

  it('on a closed complaint only a note is possible (AC-10.6)', async () => {
    await open(() => json(handled({ status: 'CLOSED', closedHow: 'AUTO', actions: {} })));
    await loaded();
    expect(state('entry-REPLY').disabled).toBe(true);
    expect(state('entry-send').disabled).toBe(false);
    await press('entry-REPLY');
    expect(state('entry-NOTE').checked).toBe(true);
    expect(screen.getByText('This complaint is closed.')).toBeTruthy();
  });
});

describe('a handler who raised the complaint himself (F-009 AC-5.9, design 0.7)', () => {
  const own = (over: Parameters<typeof handled>[0] = {}) =>
    handled({ isRaiser: true, raiserActions: { comment: true, withdraw: true }, ...over });

  it('answers in a part of its own, through the address of the raiser and with the status version', async () => {
    const s = await open(() => json(own()), { [`POST ${MINE_URL}/withdraw`]: () => json(mine()) }, both);
    const part = within(await screen.findByTestId('own-complaint'));
    expect(part.getByText('You raised this complaint')).toBeTruthy();
    await press('step-withdraw');
    await press('step-withdraw-send');
    await waitFor(() => expect(bodies(s, `POST ${MINE_URL}/withdraw`)).toEqual([{ statusVersion: 4 }]));
  });

  it('a comment there is one of the resident, a text in the other box is a note', async () => {
    const s = await open(
      () => json(own()),
      { [`POST ${MINE_URL}/comments`]: () => json(mine()), [`POST ${HANDLER_URL}/entries`]: () => json(own()) },
      both,
    );
    await loaded();
    await type('comment-text', 'As a resident');
    await press('comment-send');
    await screen.findByText('Your comment was sent.');
    await type('entry-text', 'As a handler');
    await press('entry-send');
    await screen.findByText('The internal note was saved.');
    expect(bodies(s, `POST ${MINE_URL}/comments`)).toEqual([{ text: 'As a resident', photoIds: [] }]);
    expect(bodies(s, `POST ${HANDLER_URL}/entries`)).toEqual([{ kind: 'NOTE', text: 'As a handler', photoIds: [] }]);
  });
});
