import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { CHARGE_ID, chargeDetails } from './chargeTestData';
import { OneTimeChargeFormScreen } from './OneTimeChargeFormScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'BILLING_MANAGE', 'BILLS_VIEW', 'FLATS_VIEW'] };
const TOKEN = 'a'.repeat(64);
const PREVIEW = 'POST /api/v1/one-time-charges/preview';
const ISSUE = 'POST /api/v1/one-time-charges';
const preview = (extra: Record<string, unknown> = {}) => ({
  chargeDate: '2026-12-23',
  dueDate: '2027-01-07',
  flatCount: 2,
  total: '20000.00',
  previewToken: TOKEN,
  flats: [
    {
      flatId: 'f1',
      label: 'A-101',
      billedTo: ['Asha Patil', 'Ravi Patil'],
      method: 'FIXED_PER_FLAT',
      rate: '10000.00',
      quantity: '1.00',
      amount: '10000.00',
    },
    {
      flatId: 'f2',
      label: 'A-102',
      billedTo: [],
      method: 'FIXED_PER_FLAT',
      rate: '10000.00',
      quantity: '1.00',
      amount: '10000.00',
    },
  ],
  ...extra,
});
const page = (items: unknown[]) => json({ items, page: 0, size: 50, totalItems: items.length });
const server = (extra: Record<string, (r: Request) => Response | Promise<Response>> = {}) =>
  fakeServer({
    'GET /api/v1/me': () => json(admin),
    'GET /api/v1/one-time-charges/defaults': () =>
      json({ chargeDate: '2026-12-23', dueDate: '2027-01-07', maxDueDate: '2027-02-21', areaBasis: 'CARPET' }),
    'GET /api/v1/wings': () => page([]),
    'GET /api/v1/flats': () =>
      page([
        { id: 'f1', label: 'A-101' },
        { id: 'f2', label: 'A-102' },
      ]),
    [PREVIEW]: () => json(preview()),
    [ISSUE]: () => json(chargeDetails({ flatCount: 2, total: '20000.00' }), 201),
    ...extra,
  });
const keys = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls
    .filter(([r]) => r.method === 'POST' && r.url.endsWith('/one-time-charges'))
    .map(([r]) => r.headers.get('Idempotency-Key'));
const bodies = (s: ReturnType<typeof server>, key: string) => s.calls.filter((c) => c.key === key).map((c) => c.body);

async function fill(title = 'Lift repair', rate = '10000.00') {
  await userEvent.type(await screen.findByLabelText('Title'), title);
  await userEvent.selectOptions(screen.getByLabelText('Category'), 'REPAIRS');
  await userEvent.type(screen.getByLabelText(/Amount per flat|Rate per sq.ft/), rate);
}
const askPreview = () => userEvent.click(screen.getByRole('button', { name: 'Preview' }));
async function confirmIssue() {
  await userEvent.click(await screen.findByRole('button', { name: 'Issue 2 bills' }));
  const dialog = await screen.findByRole('alertdialog');
  expect(dialog).toHaveTextContent('2 bills, total ₹20,000.00, due 07-Jan-2027');
  await userEvent.click(within(dialog).getByRole('button', { name: 'Issue' }));
}

describe('new one-time charge (S-43): the form', () => {
  it('starts with the dates of the server, the same amount per flat, all flats and no flats chosen (AC-1.1)', async () => {
    renderApp(<OneTimeChargeFormScreen />, { fetch: server().fetch });
    expect(await screen.findByTestId('charge-date')).toHaveTextContent('23-Dec-2026');
    expect(screen.getByLabelText('Due date')).toHaveValue('2027-01-07');
    expect(screen.getByLabelText('Method')).toHaveDisplayValue('Same amount per flat');
    expect(within(screen.getByLabelText('Method')).getAllByRole('option')).toHaveLength(2);
    expect(
      within(screen.getByLabelText('Applies to'))
        .getAllByRole('option')
        .map((o) => o.textContent),
    ).toEqual(['All flats', 'Selected flats']);
    expect(screen.getByText('Residents who may see the bill will see title and description.')).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Applies to'), 'SELECTED_FLATS');
    expect(screen.getByText('No flats selected yet.')).toBeInTheDocument();
  });

  it('shows an error on each wrong field and asks for no preview (AC-1.3)', async () => {
    const s = server();
    renderApp(<OneTimeChargeFormScreen />, { fetch: s.fetch });
    await userEvent.type(await screen.findByLabelText('Title'), 'ab');
    await userEvent.selectOptions(screen.getByLabelText('Method'), 'PER_SQFT');
    await userEvent.type(screen.getByLabelText('Rate per sq.ft (₹)'), '1000.01');
    await userEvent.selectOptions(screen.getByLabelText('Applies to'), 'SELECTED_FLATS');
    fireEvent.change(screen.getByLabelText('Due date'), { target: { value: '2027-02-22' } });
    await askPreview();
    const describedBy = (label: string | RegExp) =>
      document.getElementById(`${screen.getByLabelText(label).id}-error`)?.textContent;
    expect(describedBy('Title')).toBe('This text is too long or too short');
    expect(describedBy('Category')).toBe('This field is required');
    expect(describedBy('Rate per sq.ft (₹)')).toBe('Enter a rate from 0.01 to 1000.00');
    expect(describedBy('Due date')).toBe('Choose a date from 23-Dec-2026 to 21-Feb-2027');
    expect(describedBy('Applies to')).toBe('Choose at least one flat');
    expect(s.count(PREVIEW)).toBe(0);
    // a changed field loses its error
    await userEvent.type(screen.getByLabelText('Title'), 'c');
    expect(describedBy('Title')).toBeUndefined();
  });

  it('chooses flats with the flat chooser and sends their ids (AC-1.5); a chosen flat can be removed', async () => {
    const s = server();
    renderApp(<OneTimeChargeFormScreen />, { fetch: s.fetch });
    await fill();
    await userEvent.selectOptions(screen.getByLabelText('Applies to'), 'SELECTED_FLATS');
    await userEvent.click(screen.getByRole('button', { name: 'Choose flats' }));
    await userEvent.click(await screen.findByLabelText('Choose A-101'));
    await userEvent.click(screen.getByLabelText('Choose A-102'));
    await userEvent.click(screen.getByRole('button', { name: 'Remove A-101' }));
    await askPreview();
    await screen.findByTestId('charge-preview');
    expect(bodies(s, PREVIEW)).toEqual([
      {
        title: 'Lift repair',
        category: 'REPAIRS',
        method: 'FIXED_PER_FLAT',
        rate: '10000.00',
        appliesTo: 'SELECTED_FLATS',
        flatIds: ['f2'],
        dueDate: '2027-01-07',
      },
    ]);
  });
});

describe('new one-time charge (S-43): preview, issue, result', () => {
  it('previews every flat with its basis, "Back" keeps the values, and nothing is issued (AC-1.2)', async () => {
    const s = server({
      [PREVIEW]: () =>
        json(
          preview({
            flats: [
              ...preview().flats.slice(1),
              {
                flatId: 'f3',
                label: 'A-103',
                billedTo: ['Bela Joshi'],
                method: 'PER_SQFT',
                rate: '20.00',
                quantity: '850.00',
                amount: '17000.00',
              },
            ],
          }),
        ),
    });
    renderApp(<OneTimeChargeFormScreen />, { fetch: s.fetch });
    await fill();
    await askPreview();
    const panel = await screen.findByTestId('charge-preview');
    expect(panel).toHaveFocus();
    expect(screen.getByTestId('charge-preview-summary')).toHaveTextContent(
      '2 flats · total ₹20,000.00 · due 07-Jan-2027',
    );
    expect(
      within(panel).getByRole('row', { name: /A-102.*Owner not recorded.*fixed.*₹10,000\.00/ }),
    ).toBeInTheDocument();
    expect(
      within(panel).getByRole('row', { name: /A-103.*Bela Joshi.*850\.00 sq\.ft × ₹20\.00.*₹17,000\.00/ }),
    ).toBeInTheDocument();
    await userEvent.click(within(panel).getByRole('button', { name: 'Back' }));
    expect(screen.getByLabelText('Title')).toHaveValue('Lift repair');
    expect(s.count(ISSUE)).toBe(0);
  });

  it('issues what was previewed after a confirm, and shows the bills made, the total and the charge (AC-2.1)', async () => {
    const s = server();
    renderApp(<OneTimeChargeFormScreen />, { fetch: s.fetch });
    await fill();
    await userEvent.type(screen.getByLabelText('Description (optional)'), 'SGM of 12-Dec-2026');
    await askPreview();
    await confirmIssue();
    expect(await screen.findByTestId('charge-result')).toHaveTextContent('2 bills made, total ₹20,000.00.');
    expect(screen.getByRole('link', { name: 'Open the charge' })).toHaveAttribute(
      'href',
      `/billing/charges/${CHARGE_ID}`,
    );
    expect(bodies(s, ISSUE)).toEqual([{ charge: bodies(s, PREVIEW)[0], previewToken: TOKEN }]);
    expect(bodies(s, PREVIEW)[0]).toMatchObject({ description: 'SGM of 12-Dec-2026' });

    // a new charge is a new form with a new key
    await userEvent.click(screen.getByRole('button', { name: 'New one-time charge' }));
    expect(screen.getByLabelText('Title')).toHaveValue('');
    await fill('Second charge');
    await askPreview();
    await confirmIssue();
    await screen.findByTestId('charge-result');
    const [first, second] = keys(s);
    expect(first).toMatch(/^[0-9a-f-]{36}$/);
    expect(second).not.toBe(first);
  });

  it.each([
    ['billing is busy', () => problem(409, 'BILLING_BUSY'), /Billing is busy/],
    ['the connection is lost', () => Promise.reject(new TypeError('Failed to fetch')), /server cannot be reached/],
  ])('when %s, the preview stays and the next try has the same key (AC-2.4, 2.5)', async (_name, fail, text) => {
    let tries = 0;
    const s = server({
      [ISSUE]: () => (++tries === 1 ? fail() : json(chargeDetails({ flatCount: 2, total: '20000.00' }), 200)),
    });
    renderApp(<OneTimeChargeFormScreen />, { fetch: s.fetch });
    await fill();
    await askPreview();
    await confirmIssue();
    expect(await screen.findByTestId('charge-failure')).toHaveTextContent(text);
    expect(screen.getByTestId('charge-preview')).toBeInTheDocument();
    await confirmIssue();
    await screen.findByTestId('charge-result');
    const sent = keys(s);
    expect(sent).toHaveLength(2);
    expect(sent[0]).toBe(sent[1]);
    expect(bodies(s, ISSUE)[0]).toEqual(bodies(s, ISSUE)[1]);
  });

  it('when the flats changed, the form comes back with its values, a new preview is needed, the key stays (AC-2.6)', async () => {
    let tries = 0;
    const s = server({
      [ISSUE]: () => (++tries === 1 ? problem(409, 'CHARGE_PREVIEW_STALE') : json(chargeDetails(), 201)),
    });
    renderApp(<OneTimeChargeFormScreen />, { fetch: s.fetch });
    await fill();
    await askPreview();
    await confirmIssue();
    expect(await screen.findByTestId('charge-failure')).toHaveTextContent('The flats changed. Please preview again.');
    expect(screen.queryByTestId('charge-preview')).not.toBeInTheDocument();
    expect(screen.getByLabelText('Title')).toHaveValue('Lift repair');
    await askPreview();
    await confirmIssue();
    await screen.findByTestId('charge-result');
    expect(s.count(PREVIEW)).toBe(2);
    expect(new Set(keys(s)).size).toBe(1);
  });

  it('puts the field errors of the issue call (charge.title) next to their fields', async () => {
    const s = server({
      [ISSUE]: () =>
        problem(400, 'VALIDATION_FAILED', {
          fieldErrors: [{ field: 'charge.dueDate', messageKey: 'validation.dateRange', message: 'x' }],
        }),
    });
    renderApp(<OneTimeChargeFormScreen />, { fetch: s.fetch });
    await fill();
    await askPreview();
    await confirmIssue();
    expect(await screen.findByText('Choose a date from 23-Dec-2026 to 21-Feb-2027')).toBeInTheDocument();
  });

  it('names the flat whose amount is too large (AC-1.6) and says why a charge was not issued (AC-2.3)', async () => {
    const s = server({
      [PREVIEW]: () => problem(422, 'CHARGE_AMOUNT_OUT_OF_RANGE', { flatLabel: 'A-102', amount: '10000000.00' }),
    });
    const first = renderApp(<OneTimeChargeFormScreen />, { fetch: s.fetch });
    await fill();
    await askPreview();
    expect(await screen.findByTestId('charge-failure')).toHaveTextContent(
      'The amount for flat A-102 is outside ₹0.01 to ₹99,99,999.99.',
    );
    first.unmount();
    const s2 = server({ [ISSUE]: () => problem(422, 'CHARGE_ISSUE_FAILED', { failureCode: 'BILL_NUMBER_LIMIT' }) });
    renderApp(<OneTimeChargeFormScreen />, { fetch: s2.fetch });
    await fill();
    await askPreview();
    await confirmIssue();
    expect(await screen.findByTestId('charge-failure')).toHaveTextContent(
      'The charge could not be issued. Nothing was saved. The bill numbers of this year are used up.',
    );
    expect(screen.getByLabelText('Title')).toHaveValue('Lift repair');
  });

  it('a form that was already used links to the charge it made', async () => {
    const s = server({ [ISSUE]: () => problem(409, 'CHARGE_ALREADY_ISSUED', { chargeId: CHARGE_ID }) });
    renderApp(<OneTimeChargeFormScreen />, { fetch: s.fetch });
    await fill();
    await askPreview();
    await confirmIssue();
    expect(await screen.findByText('This form was already used for another charge.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Open the charge' })).toHaveAttribute(
      'href',
      `/billing/charges/${CHARGE_ID}`,
    );
  });

  it('nothing can be issued twice while the request runs', async () => {
    let answer: (r: Response) => void = () => undefined;
    const s = server({ [ISSUE]: () => new Promise<Response>((resolve) => (answer = resolve)) });
    renderApp(<OneTimeChargeFormScreen />, { fetch: s.fetch });
    await fill();
    await askPreview();
    await confirmIssue();
    expect(await screen.findByRole('button', { name: 'Issuing…' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Back' })).toBeDisabled();
    answer(json(chargeDetails(), 201));
    await waitFor(() => expect(screen.getByTestId('charge-result')).toBeInTheDocument());
    expect(s.count(ISSUE)).toBe(1);
  });
});
