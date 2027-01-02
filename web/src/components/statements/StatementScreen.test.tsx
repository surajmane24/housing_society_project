import { act, fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { checkLine, flat, HOSTILE, line, run, statement, treasurer } from './statementTestData';
import { StatementScreen } from './StatementScreen';

const S = statement(1);
const BASE = `/api/v1/bank-statements/${S.id}`;
const LINES = '/api/v1/bank-statement-lines';
const RUN = `/api/v1/bank-statement-record-runs/${run().id}`;
const SUMMARY = { payments: 5, lines: 5, total: '17500.00', flats: 4, stamp: 'stamp-1' };
type Handler = (request: Request) => Response | Promise<Response>;

/** `byTab`: the lines of each tab; every line that is asked for is counted in `asked`. */
function open(byTab: Record<string, unknown[]>, more: Record<string, Handler> = {}, s: unknown = S) {
  const asked: URLSearchParams[] = [];
  const server = fakeServer({
    'GET /api/v1/me': () => json(treasurer),
    'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
    'GET /api/v1/flats': () =>
      json({
        items: [flat(1, 'A-302'), flat(2, 'B-302'), flat(3, 'A-301')],
        page: 0,
        size: 50,
        totalItems: 3,
      }),
    [`POST ${BASE}/match`]: () => json(s),
    [`GET ${BASE}`]: () => json(s),
    [`GET ${BASE}/lines`]: (r) => {
      const query = new URL(r.url).searchParams;
      asked.push(query);
      const items = byTab[query.get('tab')!] ?? [];
      return json({ items, page: 0, size: 20, totalItems: items.length });
    },
    [`GET ${BASE}/record-summary`]: () => json(SUMMARY),
    ...more,
  });
  renderApp(<StatementScreen id={S.id} />, { fetch: server.fetch });
  return { ...server, asked };
}
/** Every value stands twice in the table, once for a phone; the last one is the one of the wide table. */
const last = async (name: string | RegExp) => (await screen.findAllByRole('button', { name })).at(-1)!;
const press = async (name: string | RegExp) => userEvent.click(await last(name));
const dialog = () => screen.getByRole('alertdialog');
const sent = (s: { calls: { key: string; body: unknown }[] }, key: string) =>
  s.calls.filter((c) => c.key === key).map((c) => c.body);
const openTab = async (tab: string) => userEvent.click(await screen.findByTestId(`tab-${tab}`));

describe('one statement (S-65): its lines', () => {
  it('matches the lines once before it reads them, and shows account, period, sum and the tabs with their counts (AC-4.7, AC-6.1)', async () => {
    const s = open({ MATCHED: [line(1)] });
    await screen.findAllByText('SUNITA RAO');
    const order = s.calls.map((c) => c.key).filter((k) => k.includes(S.id));
    expect(order[0]).toBe(`POST ${BASE}/match`);
    expect(s.count(`POST ${BASE}/match`)).toBe(1);
    expect(screen.getByRole('heading', { level: 1, name: 'Saraswat current ··0001' })).toBeInTheDocument();
    expect(screen.getByTestId('statement-sum')).toHaveTextContent('12 lines, ₹1,23,456.50');
    const tabs = within(screen.getByRole('group', { name: 'Lines by state' })).getAllByRole('button');
    expect(tabs.map((b) => b.textContent)).toEqual(['Matched 5', 'Check 2', 'No match 1', 'Done 3', 'Set aside 1']);
    expect(tabs[0]).toHaveAttribute('aria-pressed', 'true');
  });

  it('shows the flat with its reason, the dues now and what the amount does; the bank text is plain text (AC-5.2, AC-5.7, AC-11.7)', async () => {
    open({ MATCHED: [line(1)] });
    const row = (await screen.findAllByText(HOSTILE))[0]!.closest('tr')!;
    expect(row).toHaveTextContent('Flat A-302 in the bank text');
    expect(row).toHaveTextContent('Dues now ₹3,500.00: settles all dues');
    expect(row).toHaveTextContent('Received from: Leela Menon');
    expect(row.querySelector('script')).toBeNull();
    expect(row.querySelector('a[href*="evil"]')).toBeNull();
    for (const e of row.querySelectorAll('[aria-label], [title]'))
      expect(`${e.getAttribute('aria-label')} ${e.getAttribute('title')}`).not.toContain('evil');
  });

  it('says so when earlier lines of the statement already settle the dues, and only then (AC-5.7)', async () => {
    const effect = (kind: string, amount: string) => ({ duesNow: '3500.00', kind, amount });
    open({
      MATCHED: [
        line(1, { effect: effect('ADVANCE', '3500.00') }),
        line(2, { amount: '1000.00', openAmount: '1000.00', effect: effect('LEAVES_OPEN', '2500.00') }),
        line(3, { amount: '4000.00', openAmount: '4000.00', effect: effect('ADVANCE', '500.00') }),
      ],
    });
    const notes = await screen.findAllByText(/Earlier lines of this statement for the flat are counted in/);
    expect(new Set(notes.map((n) => n.closest('tr')))).toEqual(
      new Set([screen.getAllByText('Row 9')[0]!.closest('tr')]),
    );
    expect(notes[0]).toHaveTextContent('Dues now ₹3,500.00: ₹3,500.00 becomes advance. Earlier');
  });

  it('opens with the first tab that has lines', async () => {
    const counts = { ...S.counts, matched: 0 };
    const s = open({ CHECK: [checkLine(1)] }, {}, statement(1, { counts }));
    await last(/^Choose B-302/);
    expect(s.asked.map((q) => q.get('tab'))).toEqual(['CHECK']);
  });

  it('shows the lines as they were when they cannot be matched now', async () => {
    open({ MATCHED: [line(1)] }, { [`POST ${BASE}/match`]: () => problem(503, 'SERVICE_UNAVAILABLE') });
    expect(await screen.findByText(/You see them as they were last time/)).toBeInTheDocument();
    expect(await screen.findAllByText('SUNITA RAO')).not.toHaveLength(0);
  });

  it('a statement of another society or without money in has its own text', async () => {
    open(
      {},
      { [`POST ${BASE}/match`]: () => problem(404, 'NOT_FOUND'), [`GET ${BASE}`]: () => problem(404, 'NOT_FOUND') },
    );
    expect(await screen.findByText('The statement could not be loaded.')).toBeInTheDocument();
  });
  it('a file without a new line says so and has no list (E-12, AC-4.1)', async () => {
    const s = open({}, {}, statement(1, { lines: 0 }));
    expect(await screen.findByText(/^This file has no new line/)).toBeInTheDocument();
    expect(s.asked).toHaveLength(0);
  });

  it('searches on the server, in the tab that is open', async () => {
    const s = open({ MATCHED: [line(1)] });
    await userEvent.type(await screen.findByRole('searchbox'), 'sunita');
    await waitFor(() => expect(s.asked.at(-1)!.get('search')).toBe('sunita'));
    expect(s.asked.at(-1)!.get('tab')).toBe('MATCHED');
  });
});

describe('one statement (S-65): what a person decides', () => {
  const answer = (now: unknown) => () => json(now);

  it('one press on a suggestion chooses that flat for what is open, with the version on the screen (AC-5.3, AC-6.2)', async () => {
    const chosen = line(1, { flat: flat(2, 'B-302'), chosenByName: 'Asha Patil' });
    const s = open({ CHECK: [checkLine(1)] }, { [`PUT ${LINES}/${line(1).id}/flats`]: answer(chosen) });
    await openTab('CHECK');
    expect((await last(/^Choose B-302/)).closest('li')).toHaveTextContent(
      'Name of an owner or tenant · Amount equals the dues',
    );
    await press(/^Choose B-302/);
    expect(await screen.findByText(/is now under "Matched"/)).toHaveTextContent('03-Dec-2026, ₹3,500.00');
    expect(sent(s, `PUT ${LINES}/${line(1).id}/flats`)).toEqual([
      { version: 7, parts: [{ flatId: flat(2, '').id, amount: '3500.00' }] },
    ]);
  });

  it('any flat can be chosen in a list where only one is possible', async () => {
    const s = open({ CHECK: [checkLine(1)] }, { [`PUT ${LINES}/${line(1).id}/flats`]: answer(line(1)) });
    await openTab('CHECK');
    await press(/^Choose flat/);
    await userEvent.click(within(dialog()).getByRole('button', { name: 'Use this flat' }));
    expect(within(dialog()).getByText('Choose at least one flat')).toBeInTheDocument();
    await userEvent.click(await within(dialog()).findByRole('radio', { name: 'Choose A-302' }));
    await userEvent.click(within(dialog()).getByRole('radio', { name: 'Choose A-301' }));
    await userEvent.click(within(dialog()).getByRole('button', { name: 'Use this flat' }));
    await waitFor(() => expect(screen.queryByRole('alertdialog')).toBeNull());
    expect(sent(s, `PUT ${LINES}/${line(1).id}/flats`)).toEqual([
      { version: 7, parts: [{ flatId: flat(3, '').id, amount: '3500.00' }] },
    ]);
  });

  it('divides a line only when 2 to 10 flats get exactly its amount (AC-6.3)', async () => {
    const s = open({ CHECK: [checkLine(1)] }, { [`PUT ${LINES}/${line(1).id}/flats`]: answer(line(1)) });
    await openTab('CHECK');
    await press(/^Divide/);
    const box = within(dialog());
    await userEvent.click(await box.findByRole('checkbox', { name: 'Choose A-302' }));
    await userEvent.click(box.getByRole('button', { name: 'Divide the line' }));
    expect(box.getByText('Choose at least 2 flats.')).toBeInTheDocument();
    await userEvent.click(box.getByRole('checkbox', { name: 'Choose B-302' }));
    await userEvent.type(box.getByLabelText('Amount for A-302'), '1e2');
    await userEvent.type(box.getByLabelText('Amount for B-302'), '2000.5');
    await userEvent.click(box.getByRole('button', { name: 'Divide the line' }));
    expect(box.getByText('Enter an amount with at most 2 decimals')).toBeInTheDocument();
    await userEvent.clear(box.getByLabelText('Amount for A-302'));
    await userEvent.type(box.getByLabelText('Amount for A-302'), '1500');
    expect(box.getByTestId('rest-to-place')).toHaveTextContent('Too much by ₹0.50');
    await userEvent.click(box.getByRole('button', { name: 'Divide the line' }));
    expect(box.getByText('The amounts together must be ₹3,500.00')).toBeInTheDocument();
    await userEvent.clear(box.getByLabelText('Amount for A-302'));
    await userEvent.type(box.getByLabelText('Amount for A-302'), '1499.50');
    expect(box.getByTestId('rest-to-place')).toHaveTextContent('Still to place: ₹0.00');
    expect(s.count(`PUT ${LINES}/${line(1).id}/flats`)).toBe(0);
    await userEvent.click(box.getByRole('button', { name: 'Divide the line' }));
    await waitFor(() => expect(screen.queryByRole('alertdialog')).toBeNull());
    expect(sent(s, `PUT ${LINES}/${line(1).id}/flats`)).toEqual([
      {
        version: 7,
        parts: [
          { flatId: flat(1, '').id, amount: '1499.50' },
          { flatId: flat(2, '').id, amount: '2000.5' },
        ],
      },
    ]);
  });

  const parts = [
    { flat: flat(1, 'A-302'), amount: '1500.00', status: 'PLANNED' },
    { flat: flat(2, 'B-302'), amount: '2000.00', status: 'PLANNED' },
  ];
  const divided = (extra = {}) => line(1, { flat: undefined, effect: undefined, parts, ...extra });

  it('a divided line shows no owner as if he stood on every receipt (14.2)', async () => {
    open({ MATCHED: [divided()] });
    expect(await screen.findAllByText('Each receipt carries the main owner of its own flat.')).not.toHaveLength(0);
    expect(screen.queryAllByText(/Leela Menon/)).toHaveLength(0);
  });

  it('says before typing that the name stands on every receipt of a divided line (Q28)', async () => {
    const typed = divided({ receivedFrom: 'SUNITA RAO', receivedFromSource: 'BANK_TEXT' });
    const s = open({ MATCHED: [divided()] }, { [`PATCH ${LINES}/${line(1).id}`]: answer(typed) });
    await press(/^Change name/);
    const field = within(dialog()).getByLabelText('Received from');
    expect(field).toHaveValue('');
    expect(field).toHaveAccessibleDescription('This name is printed on the receipt of every flat of this line.');
    await userEvent.click(within(dialog()).getByRole('button', { name: /Take the name in the bank text/ }));
    await userEvent.click(within(dialog()).getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(screen.queryByRole('alertdialog')).toBeNull());
    expect(sent(s, `PATCH ${LINES}/${line(1).id}`)).toEqual([{ version: 7, receivedFrom: 'SUNITA RAO' }]);
  });
  it('shows the typed name of a divided line with the same hint', async () => {
    open({ MATCHED: [divided({ receivedFrom: 'Ravi Rao', receivedFromSource: 'TYPED' })] });
    expect(
      await screen.findAllByText('This name is printed on the receipt of every flat of this line.'),
    ).not.toHaveLength(0);
    expect(screen.getAllByText('Ravi Rao')).not.toHaveLength(0);
  });

  it('asks for a reference, checks its form, and shows the refusal beside the field (AC-6.4)', async () => {
    const open1 = line(1, { reference: undefined, needs: ['REFERENCE'], ticked: false });
    const s = open(
      { MATCHED: [open1] },
      {
        [`PATCH ${LINES}/${line(1).id}`]: () => problem(409, 'LINE_REFERENCE_ON_OTHER_LINE', { detail: 'On another.' }),
      },
    );
    expect(await screen.findAllByText('Type the reference before this line can be recorded')).not.toHaveLength(0);
    expect(screen.queryByRole('checkbox')).toBeNull();
    await press(/^Type reference/);
    const box = within(dialog());
    await userEvent.click(box.getByRole('button', { name: 'Save' }));
    expect(box.getByText('This field is required')).toBeInTheDocument();
    await userEvent.type(box.getByLabelText('Reference'), 'ab-12');
    await userEvent.click(box.getByRole('button', { name: 'Save' }));
    expect(box.getByText('Enter 6 to 35 letters or digits, no spaces')).toBeInTheDocument();
    await userEvent.clear(box.getByLabelText('Reference'));
    await userEvent.type(box.getByLabelText('Reference'), 'abc123456{Enter}');
    expect(await box.findByText('On another.')).toBeInTheDocument();
    expect(sent(s, `PATCH ${LINES}/${line(1).id}`)).toEqual([{ version: 7, reference: 'ABC123456' }]);
    // another reference may be tried at once
    expect(box.getByRole('button', { name: 'Save' })).toBeEnabled();
  });

  it('the tick is "not now" on the server; only a line that is ready has one (AC-7.1)', async () => {
    const s = open(
      { MATCHED: [line(1), line(2, { kind: 'CHEQUE', ticked: false })] },
      { [`PATCH ${LINES}/${line(1).id}`]: answer(line(1, { ticked: false, hold: true })) },
    );
    const tick = await screen.findByRole('checkbox', { name: 'Record the line of 03-Dec-2026, ₹3,500.00' });
    expect(tick).toBeChecked();
    await userEvent.click(tick);
    await screen.findByText(/is saved/);
    expect(sent(s, `PATCH ${LINES}/${line(1).id}`)).toEqual([{ version: 7, hold: true }]);
  });

  it('sets a line aside with a reason; "Other" needs words (AC-6.6)', async () => {
    const s = open(
      { NO_MATCH: [checkLine(1, { state: 'NO_MATCH', suggestions: [] })] },
      { [`POST ${LINES}/${line(1).id}/set-aside`]: answer(line(1, { state: 'SET_ASIDE' })) },
    );
    await openTab('NO_MATCH');
    await press(/^Set aside:/);
    const box = within(dialog());
    await userEvent.click(box.getByRole('button', { name: 'Set aside' }));
    expect(box.getByText('This field is required')).toBeInTheDocument();
    await userEvent.selectOptions(box.getByLabelText('Reason'), 'OTHER');
    await userEvent.type(box.getByLabelText(/What is it/), 'abc');
    await userEvent.click(box.getByRole('button', { name: 'Set aside' }));
    expect(s.count(`POST ${LINES}/${line(1).id}/set-aside`)).toBe(0);
    await userEvent.type(box.getByLabelText(/What is it/), ' hall rent');
    await userEvent.click(box.getByRole('button', { name: 'Set aside' }));
    await screen.findByText(/is now under "Set aside"/);
    expect(sent(s, `POST ${LINES}/${line(1).id}/set-aside`)).toEqual([
      { version: 7, reason: 'OTHER', note: 'abc hall rent' },
    ]);
  });

  it('brings a line back, and shows who set it aside and why', async () => {
    const aside = checkLine(1, {
      state: 'SET_ASIDE',
      setAside: { reason: 'INTEREST', byName: 'Asha Patil', at: '2027-01-02T05:30:00Z' },
    });
    const s = open(
      { SET_ASIDE: [aside] },
      { [`POST ${LINES}/${line(1).id}/bring-back`]: answer(checkLine(1, { state: 'NO_MATCH' })) },
    );
    await openTab('SET_ASIDE');
    expect((await last(/^Bring back/)).closest('tr')).toHaveTextContent(/Interest.*Asha Patil, 02-Jan-2027/);
    expect(screen.queryByRole('button', { name: /^Divide/ })).toBeNull();
    await press(/^Bring back/);
    await screen.findByText(/is now under "No match"/);
    expect(sent(s, `POST ${LINES}/${line(1).id}/bring-back`)).toEqual([{ version: 7 }]);
  });

  const KNOWN = {
    paymentId: 'p1',
    receiptNumber: 'R/2026-27/000031',
    flatLabel: 'A-302',
    amount: '3500.00',
    receivedOn: '2026-12-02',
  };
  it('a hint leads to the receipt, and one press says "it is this receipt" (A-5)', async () => {
    const s = open(
      { CHECK: [checkLine(1, { known: { ...KNOWN, why: 'SAME_FLAT_AMOUNT_NEAR' } })] },
      { [`POST ${LINES}/${line(1).id}/set-aside`]: answer(line(1, { state: 'SET_ASIDE' })) },
    );
    await openTab('CHECK');
    expect(await screen.findAllByText(/Maybe already recorded: receipt R\/2026-27\/000031/)).not.toHaveLength(0);
    expect(screen.getAllByRole('link', { name: 'Receipt R/2026-27/000031' })[0]).toHaveAttribute(
      'href',
      '/payments/p1',
    );
    await press(/^It is this receipt/);
    await screen.findByText(/is now under "Set aside"/);
    expect(sent(s, `POST ${LINES}/${line(1).id}/set-aside`)).toEqual([{ version: 7, reason: 'ALREADY_RECORDED' }]);
  });
  it.each([
    ['TEXT_NOT_CLEAR', 'The bank text holds more that HSP cannot read for sure'],
    ['MONEY_BACK', 'The bank text says that money came back (return, refund or reversal)'],
  ])('%s: a line with one suggested flat says why it is not ticked (design 16.12)', async (sign, text) => {
    const flat = { flatId: 'f3', label: 'B-302' };
    const reasons = [{ sign: 'FLAT_LABEL', detail: 'B-302' }, { sign }];
    open({ CHECK: [checkLine(1, { suggestions: [{ flat, reasons }] })] });
    await openTab('CHECK');
    const row = (await last(/^Choose B-302/)).closest('tr');
    expect(row).toHaveTextContent(text);
  });
  it('a reference that is almost the same: the receipt, its day and the question (design 16.9)', async () => {
    open({ CHECK: [checkLine(1, { known: { ...KNOWN, why: 'REFERENCE_ALIKE' } })] });
    await openTab('CHECK');
    expect((await last(/^Choose B-302/)).closest('tr')).toHaveTextContent(
      'The reference of receipt R/2026-27/000031 of 02-Dec-2026 is almost the same as this one. Maybe already recorded. (A-302)',
    );
    expect(screen.getAllByRole('button', { name: /^It is this receipt/ })).not.toHaveLength(0);
  });
  it.each(['RECEIPT_REVERSED', 'REFERENCE_OTHER_AMOUNT'])('%s: the receipt is not this money', async (why) => {
    open({ CHECK: [checkLine(1, { known: { ...KNOWN, why, amount: '500.00' } })] });
    await openTab('CHECK');
    expect(await screen.findAllByRole('link', { name: 'Receipt R/2026-27/000031' })).not.toHaveLength(0);
    expect(screen.queryByRole('button', { name: /^It is this receipt/ })).toBeNull();
  });
  it('the same reference on a line of another statement: date, row and a link, never its text', async () => {
    const otherLine = { lineId: 'l9', statementId: 's9', date: '2026-11-03', rowNumber: 12 };
    open({ CHECK: [checkLine(1, { known: { why: 'REFERENCE_ON_OTHER_LINE', otherLine } })] });
    await openTab('CHECK');
    expect((await last(/^Choose B-302/)).closest('tr')).toHaveTextContent('(03-Nov-2026, row 12)');
    expect(screen.getAllByRole('link', { name: 'Open the other statement' })[0]).toHaveAttribute(
      'href',
      '/bank-statements/s9',
    );
  });
  it('a line that is in the books already says so, also by its cheque number, with receipt and flat (AC-4.3, AC-4.6)', async () => {
    const done = checkLine(1, {
      state: 'ALREADY_RECORDED',
      kind: 'CHEQUE',
      suggestions: [],
      known: { ...KNOWN, why: 'CHEQUE_NUMBER' },
    });
    open({ DONE: [done] });
    await openTab('DONE');
    const row = (await screen.findAllByText(/Already recorded: receipt R\/2026-27\/000031/))[0]!.closest('tr')!;
    expect(row).toHaveTextContent('(A-302)');
    expect(row).not.toHaveTextContent('Maybe');
    expect(within(row).queryAllByRole('button')).toHaveLength(0);
  });

  it('a recorded line shows its receipts, and which one was reversed (AC-7.7, AC-9.2)', async () => {
    const recorded = line(1, {
      state: 'RECORDED',
      needs: [],
      parts: [
        { ...parts[0], status: 'RECORDED', paymentId: 'p1', receiptNumber: 'R/2026-27/000001' },
        { ...parts[1], status: 'REVERSED_FAILED', paymentId: 'p2', receiptNumber: 'R/2026-27/000002' },
      ],
    });
    open({ DONE: [recorded] });
    await openTab('DONE');
    const second = (await screen.findAllByRole('link', { name: 'Receipt R/2026-27/000002' }))[0]!;
    expect(second).toHaveAttribute('href', '/payments/p2');
    expect(second.parentElement).toHaveTextContent('Reversed');
    expect(screen.getAllByRole('link', { name: 'Receipt R/2026-27/000001' })[0]!.parentElement).not.toHaveTextContent(
      'Reversed',
    );
  });

  it('a cheque has no tick and no split, but the payment form as soon as its flat is known; its values stay out of the address (AC-6.5, A-12)', async () => {
    const cheque = { kind: 'CHEQUE', mode: 'CHEQUE', chequeNumber: '004512', ticked: false, needs: [] };
    open({ MATCHED: [line(1, cheque)], CHECK: [checkLine(2, cheque)] });
    const link = (await screen.findAllByRole('link', { name: /^Record cheque/ }))[0]!;
    expect(link).toHaveAttribute('href', `/dues/${flat(1, '').id}/pay`);
    expect(window.sessionStorage.length).toBe(0);
    // in a new tab the form opens empty (Q31), so nothing is left behind in this one
    fireEvent.click(link, { ctrlKey: true });
    expect(window.sessionStorage.length).toBe(0);
    fireEvent.click(link);
    expect(JSON.parse(window.sessionStorage.getItem('hsp.paymentForm') ?? '')).toEqual({
      flatId: flat(1, '').id,
      amount: '3500.00',
      receivedOn: '2026-12-03',
      mode: 'CHEQUE',
      chequeNumber: '004512',
    });
    window.sessionStorage.clear();
    expect(screen.queryByRole('checkbox')).toBeNull();
    expect(screen.queryByRole('button', { name: /^(Divide|Change reference|Change name)/ })).toBeNull();
    await openTab('CHECK');
    await last(/^Choose flat/);
    expect(screen.queryByRole('link', { name: /^Record cheque/ })).toBeNull();
  });

  it('after "changed by someone else" the person closes the dialog and looks at the line as it is now (AC-6.8)', async () => {
    const s = open(
      { MATCHED: [line(1)] },
      { [`PATCH ${LINES}/${line(1).id}`]: () => problem(409, 'CONCURRENT_MODIFICATION') },
    );
    await press(/^Change name/);
    await userEvent.type(within(dialog()).getByLabelText('Received from'), 'Ravi Rao');
    const before = s.asked.length;
    await userEvent.click(within(dialog()).getByRole('button', { name: 'Save' }));
    expect(await within(dialog()).findByText(/Someone changed this/)).toBeInTheDocument();
    expect(within(dialog()).getByLabelText('Received from')).toHaveValue('Ravi Rao');
    expect(within(dialog()).getByRole('button', { name: 'Save' })).toBeDisabled();
    await waitFor(() => expect(s.asked.length).toBeGreaterThan(before));
  });
  it('a refused press without a dialog is explained in its line', async () => {
    open(
      { CHECK: [checkLine(1)] },
      { [`PUT ${LINES}/${line(1).id}/flats`]: () => problem(409, 'CONCURRENT_MODIFICATION') },
    );
    await openTab('CHECK');
    await press(/^Choose B-302/);
    expect((await screen.findAllByText(/Someone changed this/))[0]!.closest('tr')).not.toBeNull();
  });
});

describe('one statement (S-65): the recording (US-7)', () => {
  const START = `POST ${BASE}/record-runs`;
  const NEXT = `POST ${RUN}/next`;
  const steps = (...answers: unknown[]): Handler => {
    let n = 0;
    return () => {
      const a = answers[Math.min(n++, answers.length - 1)];
      return a instanceof Response ? a.clone() : json(a);
    };
  };
  const confirm = async () => {
    await press('Record');
    await userEvent.click(await screen.findByRole('button', { name: 'Record payments' }));
  };

  it('matches again, asks once with payments, total, flats and the message, and sends back exactly what was shown (AC-7.2, AC-7.3)', async () => {
    const s = open(
      { MATCHED: [line(1)] },
      {
        [START]: () => json(run(), 201),
        [NEXT]: steps(
          run({ recordedPayments: 3, recordedLines: 3, remaining: 2 }),
          run({ recordedPayments: 5, recordedLines: 5, recordedTotal: '17500.00', remaining: 0, finished: true }),
        ),
      },
    );
    expect(await screen.findByTestId('ready')).toHaveTextContent(
      '5 payments are ready, together ₹17,500.00, for 5 flats.',
    );
    await press('Record');
    expect(await screen.findByRole('alertdialog')).toHaveTextContent(
      'Record 5 payments of ₹17,500.00 for 4 flats? The residents get a message for each payment.',
    );
    expect(s.count(`POST ${BASE}/match`)).toBe(2);
    expect(s.count(START)).toBe(0);
    await userEvent.click(screen.getByRole('button', { name: 'Record payments' }));
    expect(await screen.findByText('The recording is finished')).toBeInTheDocument();
    expect(sent(s, START)).toEqual([{ payments: 5, total: '17500.00', stamp: 'stamp-1' }]);
    expect(s.count(NEXT)).toBe(2);
    expect(screen.getByTestId('run-recorded')).toHaveTextContent('5 payments recorded, together ₹17,500.00.');
    for (const other of ['run-failed', 'run-changed', 'run-other']) expect(screen.queryByTestId(other)).toBeNull();
  });

  it('a double press starts one run', async () => {
    const s = open(
      { MATCHED: [line(1)] },
      { [START]: () => json(run(), 201), [NEXT]: steps(run({ remaining: 0, finished: true })) },
    );
    await press('Record');
    await userEvent.dblClick(await screen.findByRole('button', { name: 'Record payments' }));
    await screen.findByText('The recording is finished');
    expect(s.count(START)).toBe(1);
  });

  it('the same press after a lost connection keeps its key (AC-7.5)', async () => {
    const keys: (string | null)[] = [];
    const s = open(
      { MATCHED: [line(1)] },
      {
        [START]: (r) => {
          keys.push(r.headers.get('Idempotency-Key'));
          if (keys.length === 1) throw new TypeError('offline');
          return json(run(), 200);
        },
        [NEXT]: steps(run({ remaining: 0, finished: true })),
      },
    );
    await confirm();
    await within(dialog()).findByRole('alert');
    await userEvent.click(screen.getByRole('button', { name: 'Record payments' }));
    await screen.findByText('The recording is finished');
    expect(keys).toHaveLength(2);
    expect(keys[0]).toBe(keys[1]);
    expect(s.count(NEXT)).toBe(1);
  });

  it('other figures than confirmed: the new ones are shown, and the next press is another one', async () => {
    const keys: (string | null)[] = [];
    const now = { ...SUMMARY, payments: 4, total: '14000.00', stamp: 'stamp-2' };
    const s = open(
      { MATCHED: [line(1)] },
      {
        [START]: (r) => {
          keys.push(r.headers.get('Idempotency-Key'));
          return keys.length === 1
            ? problem(409, 'STATEMENT_SELECTION_CHANGED', { detail: 'Something changed.', summary: now })
            : json(run(), 201);
        },
        [NEXT]: steps(run({ remaining: 0, finished: true })),
      },
    );
    await confirm();
    expect(await within(dialog()).findByText('Something changed.')).toBeInTheDocument();
    expect(dialog()).toHaveTextContent('Record 4 payments of ₹14,000.00');
    await userEvent.click(screen.getByRole('button', { name: 'Record payments' }));
    await screen.findByText('The recording is finished');
    expect(sent(s, START)[1]).toEqual({ payments: 4, total: '14000.00', stamp: 'stamp-2' });
    expect(keys[0]).not.toBe(keys[1]);
  });

  const pause = () => act(async () => new Promise((done) => setTimeout(done, 50)));
  it('billing is busy: it stops, and only a person goes on (E-6)', async () => {
    const s = open(
      { MATCHED: [line(1)] },
      {
        [START]: () => json(run(), 201),
        [NEXT]: steps(
          run({ recordedPayments: 2, remaining: 3, stopped: 'BILLING_BUSY' }),
          run({ recordedPayments: 5, remaining: 0, finished: true }),
        ),
      },
    );
    await confirm();
    expect(await screen.findByText(/Billing is busy, so the recording stopped/)).toBeInTheDocument();
    await pause();
    expect(s.count(NEXT)).toBe(1);
    expect(screen.getByTestId('record-panel')).toHaveFocus();
    await press('Continue');
    await screen.findByText('The recording is finished');
    expect(s.count(NEXT)).toBe(2);
    expect(screen.getByTestId('record-panel')).toHaveFocus();
  });

  const fault = (results: unknown[], extra = {}) => run({ remaining: 3, stopped: 'LINE_FAULT', results, ...extra });
  it('a fault at one line: it stops, reads the run again and does not go on by itself (14.6)', async () => {
    const failed = { lineId: 'l2', outcome: 'FAILED', reason: 'SERVER_FAULT', receiptNumbers: [] };
    const s = open(
      { MATCHED: [line(1)] },
      {
        [START]: () => json(run(), 201),
        [NEXT]: steps(
          fault([failed], { failedLines: 1 }),
          run({ remaining: 0, finished: true, failedLines: 1, recordedPayments: 4 }),
        ),
        [`GET ${RUN}`]: () =>
          json(run({ remaining: 3, failedLines: 1, recordedPayments: 1, recordedTotal: '3500.00' })),
      },
    );
    await confirm();
    expect(await screen.findByText(/Stopped at a line that could not be recorded/)).toBeInTheDocument();
    expect(screen.getByTestId('run-recorded')).toHaveTextContent('1 payment recorded: ₹3,500.00.');
    await pause();
    expect(s.count(NEXT)).toBe(1);
    expect(s.count(`GET ${RUN}`)).toBe(1);
    await press('Continue');
    await screen.findByText('The recording is finished');
    expect(screen.getByTestId('run-failed')).toHaveTextContent('HSP could not record this line.');
  });
  it('a fault behind the saving: nobody says that the line could not be recorded (deviation 26)', async () => {
    const recorded = { lineId: 'l2', outcome: 'RECORDED', receiptNumbers: ['R/1'] };
    open(
      { MATCHED: [line(1)] },
      {
        [START]: () => json(run(), 201),
        [NEXT]: steps(fault([recorded])),
        [`GET ${RUN}`]: () => json(run({ remaining: 3, recordedPayments: 2, recordedTotal: '7000.00' })),
      },
    );
    await confirm();
    expect(await screen.findByText(/stopped because of a fault of the server/)).toBeInTheDocument();
    expect(screen.queryByText(/could not be recorded/)).toBeNull();
    expect(screen.getByTestId('run-recorded')).toHaveTextContent('2 payments recorded');
  });

  it('no answer: nothing is asked again by itself, "Continue" goes on (AC-7.5)', async () => {
    let n = 0;
    const s = open(
      { MATCHED: [line(1)] },
      {
        [START]: () => json(run(), 201),
        [NEXT]: () => {
          if (n++ === 0) throw new TypeError('offline');
          return json(run({ recordedPayments: 5, remaining: 0, finished: true }));
        },
      },
    );
    await confirm();
    expect(await screen.findByText(/nothing is recorded twice/)).toBeInTheDocument();
    await pause();
    expect(s.count(NEXT)).toBe(1);
    await press('Continue');
    await screen.findByText('The recording is finished');
  });

  it('failed, changed and taken-over lines are three different sentences, with the reasons counted (AC-7.4, 14.6)', async () => {
    const no = (reason: string, code?: string) => ({
      lineId: 'x',
      outcome: 'FAILED',
      reason,
      code,
      receiptNumbers: [],
    });
    open(
      { MATCHED: [line(1)] },
      {
        [START]: () => json(run(), 201),
        [NEXT]: steps(
          run({
            remaining: 0,
            finished: true,
            recordedPayments: 1,
            recordedTotal: '3500.00',
            failedLines: 2,
            changedLines: 1,
            otherLines: 1,
            results: [no('FLAT_GONE'), no('FLAT_GONE')],
          }),
        ),
      },
    );
    await confirm();
    expect(await screen.findByTestId('run-failed')).toHaveTextContent(
      '2 lines could not be recorded. They are still open, and the reason stands on each of them.The flat was deleted. Choose another flat. (2)',
    );
    expect(screen.getByTestId('run-changed')).toHaveTextContent(
      '1 line was changed during the run and was not recorded.',
    );
    expect(screen.getByTestId('run-other')).toHaveTextContent('1 line was recorded or taken over by somebody else.');
  });

  it('the lines cannot be changed while they are recorded', async () => {
    let go: (answer: Response) => void = () => undefined;
    open(
      { MATCHED: [line(1)] },
      { [START]: () => json(run(), 201), [NEXT]: () => new Promise<Response>((done) => (go = done)) },
    );
    await confirm();
    await screen.findByText(/^Keep this page open until it is finished\. If you leave it, the recording stops\./);
    expect(screen.getByRole('progressbar')).toHaveAttribute('max', '5');
    expect(await last(/^Divide/)).toBeDisabled();
    expect(screen.queryByRole('button', { name: 'Record' })).toBeNull();
    go(json(run({ remaining: 0, finished: true })));
    await screen.findByText('The recording is finished');
    await waitFor(async () => expect(await last(/^Divide/)).toBeEnabled());
  });
});
