import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { ComplaintScreen } from './ComplaintScreen';
import {
  both,
  COMPLAINT_ID,
  handled,
  HANDLER_URL,
  handler,
  HOSTILE,
  mine,
  MINE_URL,
  OPEN_ACTIONS,
  PEOPLE,
  resident,
  resolved,
  step,
} from './complaintTestData';

type Routes = Record<string, (r: Request) => Response | Promise<Response>>;
function open(answer: () => Response, routes: Routes = {}, me: object = handler) {
  const s = fakeServer({ 'GET /api/v1/me': () => json(me), [`GET ${HANDLER_URL}`]: answer, ...routes });
  renderApp(<ComplaintScreen id={COMPLAINT_ID} />, { fetch: s.fetch });
  return s;
}
const bodies = (s: ReturnType<typeof open>, key: string) => s.calls.filter((c) => c.key === key).map((c) => c.body);
const press = async (name: string) => userEvent.click(await screen.findByRole('button', { name }));
const dialog = () => within(screen.getByRole('alertdialog'));
const inDialog = (name: string) => userEvent.click(dialog().getByRole('button', { name }));
const type = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } });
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
const NOTE = 'What was done? The resident reads this. (5 to 1,000 characters)';
const WHY = 'Reason. Only the committee sees this. (5 to 200 characters)';

describe('one complaint for a handler (S-57; F-009 AC-6.5)', () => {
  it('shows the raiser with his flats, the assignee, the work and the targets as words (AC-6.6, 7.3, 13.1)', async () => {
    open(() =>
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
    expect(await screen.findByTestId('complaint-raiser')).toHaveTextContent('Ravi ShahA-302 (Tenant)');
    expect(screen.queryByTestId('raiser-mark')).toBeNull();
    expect(screen.getByTestId('complaint-assignee')).toHaveTextContent(
      'Vijay RaoAssigned by: Asha Patil on 20-Dec-2026, 1:00 PM',
    );
    expect(screen.getByTestId('complaint-work')).toHaveTextContent('Ramesh, plumber');
    expect(screen.getByTestId('complaint-answer-by')).toHaveTextContent('21-Dec-2026, 12:00 PM (met)');
    expect(screen.getByTestId('complaint-solve-by')).toHaveTextContent('24-Dec-2026, 12:00 PM (Past target)');
    expect(screen.getByTestId('complaint-description').textContent).toBe(HOSTILE);
    expect(screen.queryByTestId('own-complaint')).toBeNull();
  });

  it.each([
    ['LEFT_FLAT', 'The person who raised this no longer lives in this flat'],
    ['LEFT_SOCIETY', 'The person who raised this no longer lives in the society'],
  ] as const)('marks a raiser who left: %s (AC-5.6)', async (mark, text) => {
    open(() => json(handled({ raiser: { ...PEOPLE.ravi, flats: [], mark }, wasAssignedTo: 'Old Name' })));
    expect(await screen.findByTestId('raiser-mark')).toHaveTextContent(text);
    expect(screen.getByTestId('complaint-assignee')).toHaveTextContent('Unassigned (was Old Name)');
  });

  it('the history has the names, and a note and every hidden step say who reads them (AC-10.3)', async () => {
    open(() =>
      json(
        handled({
          timeline: [
            step('1', 'RAISED', { actor: PEOPLE.ravi }),
            step('2', 'ASSIGNED', { audience: 'HANDLERS', assignee: PEOPLE.vijay }),
            step('3', 'CATEGORY_CHANGED', { audience: 'HANDLERS', oldCategory: 'LIFT', newCategory: 'PARKING' }),
            step('4', 'NOTE', { audience: 'HANDLERS', text: 'He is <i>rude</i>' }),
            step('5', 'COMMENT', { actor: PEOPLE.ravi, text: 'Hello?' }),
            step('6', 'RESOLVED', { text: 'Pipe changed', targetMet: false }),
            step('7', 'REOPENED_BY_RAISER', { actor: PEOPLE.ravi, text: 'Still wet', solveBy: '2026-12-30T06:30:00Z' }),
            step('8', 'TEXT_REMOVED', { audience: 'HANDLERS', removedKind: 'COMMENT', reason: 'A <b>name</b>' }),
            step('9', 'PHOTOS_EXPIRED', { audience: 'HANDLERS', actor: null as never, removedCount: 3 }),
          ],
        }),
      ),
    );
    const list = within(await screen.findByTestId('complaint-history')).getAllByRole('listitem');
    const at = '20-Dec-2026, 12:00 PM';
    const only = 'Only the committee sees this.';
    expect(list.map((l) => l.textContent)).toEqual([
      `Ravi Shah · Complaint raised${at}`,
      `Asha Patil · Assigned to Vijay Rao${at}${only}`,
      `Asha Patil · Category changed from "Lift" to "Parking"${at}${only}`,
      `Asha Patil · Internal note: the resident cannot see this${at}He is <i>rude</i>Remove`,
      `Ravi Shah · Comment${at}Hello?Remove`,
      `Asha Patil · Marked as solved${at}After the target timePipe changedRemove`,
      `Ravi Shah · Not solved: opened again by the resident${at}New "Solve by": 30-Dec-2026, 12:00 PMStill wetRemove`,
      `Asha Patil · Text removed (comment)${at}Reason: A <b>name</b>${only}`,
      `HSP · Photos deleted 12 months after closing: 3${at}${only}`,
    ]);
    expect(list.map((l) => l.dataset.internal === 'true')).toEqual([
      false,
      false,
      false,
      true,
      false,
      false,
      false,
      false,
      false,
    ]);
  });

  it('asks only the address of handlers, never the one of the raiser', async () => {
    const s = open(() => json(handled()), {}, both);
    await screen.findByTestId('handler-view');
    expect(s.calls.map((c) => c.key).filter((k) => k.includes('/my-complaints'))).toEqual([]);
  });

  it('refused as a handler: his own complaint opens in the resident view, once asked (AC-5.9)', async () => {
    const s = open(() => problem(403, 'FORBIDDEN'), { [`GET ${MINE_URL}`]: () => json(mine()) }, both);
    expect(await screen.findByTestId('resident-view')).toBeInTheDocument();
    expect(screen.queryByTestId('handler-steps')).toBeNull();
    expect(s.count(`GET ${MINE_URL}`)).toBe(1);
  });

  it('refused by both: no longer available', async () => {
    const s = open(() => problem(404, 'NOT_FOUND'), { [`GET ${MINE_URL}`]: () => problem(404, 'NOT_FOUND') });
    expect(await screen.findByTestId('complaint-gone')).toHaveTextContent('This is no longer available');
    expect(screen.getByRole('link', { name: 'Back to all complaints' })).toHaveAttribute('href', '/complaints');
    expect(s.count(`GET ${MINE_URL}`)).toBe(1);
  });

  it('a resident never asks the address of handlers', async () => {
    const s = open(() => json(handled()), { [`GET ${MINE_URL}`]: () => json(mine()) }, resident);
    await screen.findByTestId('resident-view');
    expect(s.count(`GET ${HANDLER_URL}`)).toBe(0);
  });
});

describe('the steps of a handler follow the actions of the server (F-009 US-8)', () => {
  const BUTTONS = ['Assign', 'Start work', 'Resolve', 'Reopen', 'Change "Work given to"', 'Change category'];
  it.each([
    ['Open', OPEN_ACTIONS, ['Assign', 'Start work', 'Resolve', 'Change "Work given to"', 'Change category']],
    ['Resolved', { reopen: true, workGivenTo: true, reply: true }, ['Reopen', 'Change "Work given to"']],
    ['Closed', {}, []],
  ])('%s', async (_name, actions, expected) => {
    open(() => json(handled({ actions })));
    await screen.findByTestId('handler-view');
    expect(BUTTONS.filter((name) => screen.queryByRole('button', { name }))).toEqual(expected);
    // a handler never closes or withdraws (AC-8.6), and here he is not the raiser
    for (const name of ['Yes, it is solved', 'No, it is not solved', 'Withdraw', 'Rate'])
      expect(screen.queryByRole('button', { name })).toBeNull();
  });

  it('starts work after a question, with the state version (AC-8.1)', async () => {
    const s = open(() => json(handled()), {
      [`POST ${HANDLER_URL}/start`]: () => json(handled({ status: 'IN_PROGRESS' })),
    });
    await press('Start work');
    expect(bodies(s, `POST ${HANDLER_URL}/start`)).toEqual([]);
    await inDialog('Start work');
    await waitFor(() => expect(bodies(s, `POST ${HANDLER_URL}/start`)).toEqual([{ stateVersion: 7 }]));
    await waitFor(() => expect(screen.queryByRole('alertdialog')).toBeNull());
  });

  it('resolves with a note of 5 to 1,000 characters that may have several lines (AC-8.2, 8.3)', async () => {
    const s = open(() => json(handled()), {
      [`POST ${HANDLER_URL}/resolve`]: () => json(handled({ status: 'RESOLVED' })),
    });
    await press('Resolve');
    expect(dialog().getByText(/^The resident reads this note and gets a message\./)).toBeInTheDocument();
    type(NOTE, 'done');
    await inDialog('Resolve');
    expect(await screen.findByText('Write 5 to 1,000 characters')).toBeInTheDocument();
    type(NOTE, 'Pipe changed.\nTap changed.');
    await inDialog('Resolve');
    await waitFor(() =>
      expect(bodies(s, `POST ${HANDLER_URL}/resolve`)).toEqual([
        { stateVersion: 7, note: 'Pipe changed.\nTap changed.' },
      ]),
    );
  });

  it('one step with a message too many is refused and keeps the note (B-076)', async () => {
    open(() => json(handled()), {
      [`POST ${HANDLER_URL}/resolve`]: () => problem(429, 'COMPLAINT_UPDATE_RATE', { retryAfterSeconds: 60 }),
    });
    await press('Resolve');
    type(NOTE, 'Pipe changed.');
    await inDialog('Resolve');
    expect(
      await screen.findByText(/^Too many updates on this complaint in a short time\. Please try again after /),
    ).toBeInTheDocument();
    expect(screen.getByLabelText(NOTE)).toHaveValue('Pipe changed.');
  });

  it('"changed by someone else" keeps the note and shows the new status (AC-8.7)', async () => {
    let c = handled();
    const s = open(() => json(c), {
      [`POST ${HANDLER_URL}/resolve`]: () => {
        c = handled({ status: 'CLOSED', closedHow: 'WITHDRAWN', actions: {}, stateVersion: 8 });
        return problem(409, 'COMPLAINT_CHANGED');
      },
    });
    await press('Resolve');
    type(NOTE, 'Pipe changed.');
    await inDialog('Resolve');
    expect(
      await screen.findByText('This complaint was changed by someone else. Please open it again.'),
    ).toBeInTheDocument();
    expect(screen.getByText('The status is now: Closed (withdrawn by the resident).')).toBeInTheDocument();
    expect(screen.getByLabelText(NOTE)).toHaveValue('Pipe changed.');
    expect(dialog().getByRole('button', { name: 'Resolve' })).toBeDisabled();
    await inDialog('Go back');
    expect(screen.queryByRole('button', { name: 'Resolve' })).toBeNull();
    expect(bodies(s, `POST ${HANDLER_URL}/resolve`)).toHaveLength(1);
  });

  it('a step that is not possible names the status (AC-8.6)', async () => {
    open(() => json(handled()), {
      [`POST ${HANDLER_URL}/start`]: () =>
        problem(409, 'COMPLAINT_STEP_NOT_POSSIBLE', { complaintStatus: 'IN_PROGRESS' }),
    });
    await press('Start work');
    await inDialog('Start work');
    expect(await screen.findByText('This is not possible for a complaint that is In progress.')).toBeInTheDocument();
    expect(screen.queryByText(/Your text is still here/)).toBeNull();
  });

  it('reopens with a reason (AC-8.4)', async () => {
    const s = open(() => json(handled({ status: 'RESOLVED', actions: { reopen: true } })), {
      [`POST ${HANDLER_URL}/reopen`]: () => json(handled({ status: 'IN_PROGRESS' })),
    });
    await press('Reopen');
    type('Reason. The resident reads this. (5 to 200 characters)', 'By mistake');
    await inDialog('Reopen');
    await waitFor(() =>
      expect(bodies(s, `POST ${HANDLER_URL}/reopen`)).toEqual([{ stateVersion: 7, reason: 'By mistake' }]),
    );
  });

  it('"Work given to" starts with the present text, has its hint and can be emptied (AC-7.3)', async () => {
    const s = open(() => json(handled({ workGivenTo: 'Ramesh' })), {
      [`PUT ${HANDLER_URL}/work-given-to`]: () => json(handled()),
    });
    await press('Change "Work given to"');
    expect(dialog().getByText('A name is enough. Do not write phone numbers.')).toBeInTheDocument();
    expect(screen.getByLabelText('Work given to')).toHaveValue('Ramesh');
    type('Work given to', '');
    await inDialog('Save');
    await waitFor(() => expect(bodies(s, `PUT ${HANDLER_URL}/work-given-to`)).toEqual([{ stateVersion: 7, text: '' }]));
  });

  it('changes the category to another one (AC-8.5)', async () => {
    const s = open(() => json(handled()), {
      [`PUT ${HANDLER_URL}/category`]: () => json(handled({ category: 'LIFT' })),
    });
    await press('Change category');
    const options = within(screen.getByLabelText('Category')).getAllByRole('option');
    expect(options).toHaveLength(11);
    expect(options.map((o) => o.textContent)).not.toContain('Water supply and plumbing');
    await inDialog('Change category');
    expect(await screen.findByText('This field is required')).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Category'), 'Lift');
    await inDialog('Change category');
    await waitFor(() =>
      expect(bodies(s, `PUT ${HANDLER_URL}/category`)).toEqual([{ stateVersion: 7, category: 'LIFT' }]),
    );
  });
});

describe('taking away a text or a photo (F-009 US-11)', () => {
  const REMOVALS = `POST ${HANDLER_URL}/removals`;
  it.each([
    ['title', { target: 'TITLE' }],
    ['description', { target: 'DESCRIPTION' }],
    ['place', { target: 'PLACE' }],
    ['text of the rating', { target: 'RATING_TEXT' }],
    ['comment', { target: 'ENTRY_TEXT', targetId: 'e5' }],
    ['Photo 1 of the complaint', { target: 'PHOTO', targetId: 'p1' }],
  ])('%s: with a reason that only the committee sees (AC-11.1, 11.2)', async (what, target) => {
    const s = open(
      () =>
        json(
          handled({
            status: 'CLOSED',
            closedHow: 'CONFIRMED',
            actions: {},
            about: 'COMMON_AREA',
            flatLabel: null as never,
            place: 'B wing lift',
            photos: [photo({})] as never,
            rating: { stars: 2, text: 'words', ratedAt: '2026-12-22T07:30:00Z' } as never,
            timeline: [step('e5', 'COMMENT', { text: 'Hello?' })],
          }),
        ),
      { [REMOVALS]: () => json(handled()) },
    );
    await press(`Remove: ${what}`);
    // B-074 (AC-B074.4): read before the first letter, also with a screen reader
    expect(screen.getByLabelText(WHY)).toHaveAccessibleDescription(
      'The reason is kept for good and cannot be removed. Do not write names, phone numbers or the removed text in it.',
    );
    await inDialog('Remove');
    expect(await screen.findByText('This field is required')).toBeInTheDocument();
    type(WHY, 'A phone number');
    await inDialog('Remove');
    await waitFor(() => expect(bodies(s, REMOVALS)).toEqual([{ ...target, reason: 'A phone number' }]));
  });

  it('an own photo needs no reason while the complaint is not closed (AC-11.3)', async () => {
    const s = open(() => json(handled({ photos: [photo({ mine: true })] as never })), {
      [REMOVALS]: () => json(handled()),
    });
    await press('Remove: Photo 1 of the complaint');
    expect(screen.queryByLabelText(WHY)).toBeNull();
    await inDialog('Remove photo');
    await waitFor(() => expect(bodies(s, REMOVALS)).toEqual([{ target: 'PHOTO', targetId: 'p1' }]));
  });

  it('what is gone has no "Remove" any more', async () => {
    open(() =>
      json(
        handled({
          title: null as never,
          titleRemovedAt: '2026-12-21T06:30:00Z',
          about: 'COMMON_AREA',
          flatLabel: null as never,
          placeRemovedAt: '2026-12-21T06:30:00Z',
          photos: [photo({ id: null, kind: null, state: 'REMOVED' })] as never,
          timeline: [step('e5', 'NOTE', { audience: 'HANDLERS', textRemovedAt: '2026-12-21T06:30:00Z' })],
        }),
      ),
    );
    await screen.findByTestId('handler-view');
    expect(screen.getAllByRole('button', { name: /^Remove/ }).map((b) => b.getAttribute('aria-label'))).toEqual([
      'Remove: description',
    ]);
    expect(screen.getByTestId('complaint-about')).toHaveTextContent(
      'Common area (Removed by the committee on 21-Dec-2026)',
    );
  });
});

describe('a handler who raised the complaint himself (F-009 AC-5.9, design 0.7)', () => {
  const own = () =>
    handled({
      status: 'RESOLVED',
      statusVersion: 6,
      confirmUntil: '2026-12-29T06:30:00Z',
      isRaiser: true,
      actions: { reopen: true, reply: true },
      raiserActions: { comment: true, confirm: true, notSolved: true },
      timeline: [step('1', 'RESOLVED', { text: 'Pipe changed' })],
    });

  it('answers in a part of its own, through the address of the raiser and with the status version', async () => {
    const s = open(() => json(own()), { [`POST ${MINE_URL}/not-solved`]: () => json(resolved()) }, both);
    const part = within(await screen.findByTestId('own-complaint'));
    expect(part.getByText('You raised this complaint')).toBeInTheDocument();
    expect(part.getByTestId('complaint-question')).toBeInTheDocument();
    await userEvent.click(part.getByRole('button', { name: 'No, it is not solved' }));
    type('What is still wrong? (5 to 500 characters)', 'Still wet');
    await inDialog('No, it is not solved');
    await waitFor(() =>
      expect(bodies(s, `POST ${MINE_URL}/not-solved`)).toEqual([{ statusVersion: 6, reason: 'Still wet' }]),
    );
  });

  it('a comment there is one of the resident, a text in the other box is a note', async () => {
    const s = open(
      () => json(own()),
      {
        [`POST ${MINE_URL}/comments`]: () => json(resolved()),
        [`POST ${HANDLER_URL}/entries`]: () => json(own()),
      },
      both,
    );
    await screen.findByTestId('own-complaint');
    type('Comment', 'As a resident');
    await press('Send comment');
    await screen.findByText('Your comment was sent.');
    type('Text of the internal note', 'As a handler');
    await press('Save note');
    await screen.findByText('The internal note was saved.');
    expect(bodies(s, `POST ${MINE_URL}/comments`)).toEqual([{ text: 'As a resident', photoIds: [] }]);
    expect(bodies(s, `POST ${HANDLER_URL}/entries`)).toEqual([{ kind: 'NOTE', text: 'As a handler', photoIds: [] }]);
  });
});
