import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { CHARGE_ID, chargeDetails, TITLE } from './chargeTestData';
import { OneTimeChargeScreen } from './OneTimeChargeScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'BILLING_MANAGE', 'BILLS_VIEW'] };
const PATH = `/api/v1/one-time-charges/${CHARGE_ID}`;
const server = (extra: Record<string, () => Response> = {}, me: object = admin) =>
  fakeServer({ 'GET /api/v1/me': () => json(me), [`GET ${PATH}`]: () => json(chargeDetails()), ...extra });

async function fillCancel(reason: string, typed: string) {
  await userEvent.click(await screen.findByRole('button', { name: 'Cancel whole charge' }));
  const dialog = await screen.findByRole('alertdialog');
  await userEvent.type(within(dialog).getByLabelText(/Reason/), reason);
  await userEvent.type(within(dialog).getByLabelText('Type the number of live bills'), typed);
  await userEvent.click(within(dialog).getByRole('button', { name: 'Cancel all its bills' }));
  return dialog;
}

describe('one one-time charge (S-44)', () => {
  it('shows all its data, the live and cancelled bills, what is unpaid, and "Show bills" (AC-4.2)', async () => {
    renderApp(<OneTimeChargeScreen id={CHARGE_ID} />, { fetch: server().fetch });
    expect(await screen.findByTestId('charge-title')).toHaveTextContent(TITLE);
    const facts: Record<string, string> = {
      category: 'Repairs and works',
      status: 'Partly cancelled',
      description: 'As decided in the SGM of 12-Dec-2026',
      method: 'Same amount per flat',
      rate: '₹10,000.00',
      appliesTo: 'All flats',
      flats: '248',
      chargeDate: '23-Dec-2026',
      dueDate: '07-Jan-2027',
      total: '₹24,80,000.00',
      issuedBy: 'Meera Joshi, 23-Dec-2026',
      liveBills: '247',
      cancelledBills: '1',
      liveTotal: '₹24,70,000.00',
      outstanding: '₹24,60,000.00',
    };
    for (const [key, text] of Object.entries(facts))
      expect(screen.getByTestId(`charge-${key}`)).toHaveTextContent(text);
    expect(screen.getByRole('link', { name: 'Show bills' })).toHaveAttribute('href', `/bills?chargeId=${CHARGE_ID}`);
  });

  it('a rate per sq.ft is named as such, and an empty description has no row', async () => {
    const perSqft = chargeDetails({ method: 'PER_SQFT', rate: '20.00', description: undefined });
    renderApp(<OneTimeChargeScreen id={CHARGE_ID} />, {
      fetch: server({ [`GET ${PATH}`]: () => json(perSqft) }).fetch,
    });
    expect(await screen.findByText('Rate per sq.ft (₹)')).toBeInTheDocument();
    expect(screen.queryByTestId('charge-description')).not.toBeInTheDocument();
  });

  it('"Cancel whole charge" needs a reason and the number of live bills, then shows who cancelled and why (AC-5.3)', async () => {
    let now = chargeDetails();
    const s = server({
      [`GET ${PATH}`]: () => json(now),
      [`POST ${PATH}/cancel`]: () => {
        now = chargeDetails({
          status: 'CANCELLED',
          liveBills: 0,
          cancelledBills: 248,
          cancellation: { reason: 'Wrong amount', cancelledByName: 'Asha Patil', cancelledAt: '2026-12-24T05:00:00Z' },
        });
        return json(now);
      },
    });
    renderApp(<OneTimeChargeScreen id={CHARGE_ID} />, { fetch: s.fetch });
    const dialog = await fillCancel('Wrong amount', '248');
    expect(await within(dialog).findByText('Type the number of bills exactly as shown')).toBeInTheDocument();
    expect(s.count(`POST ${PATH}/cancel`)).toBe(0);
    const typed = within(dialog).getByLabelText('Type the number of live bills');
    await userEvent.clear(typed);
    await userEvent.type(typed, '247');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Cancel all its bills' }));
    expect(await screen.findByText('This whole charge was cancelled')).toBeInTheDocument();
    expect(s.calls.find((c) => c.key === `POST ${PATH}/cancel`)!.body).toEqual({
      reason: 'Wrong amount',
      confirmLiveBills: 247,
    });
    expect(screen.getByText(/Asha Patil, 24-Dec-2026/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Cancel whole charge' })).not.toBeInTheDocument();
  });

  it('a bill with a payment is named and nothing is closed (AC-5.4)', async () => {
    const s = server({
      [`POST ${PATH}/cancel`]: () => problem(409, 'BILL_HAS_PAYMENT', { billNumber: '2026-27/000513' }),
    });
    renderApp(<OneTimeChargeScreen id={CHARGE_ID} />, { fetch: s.fetch });
    const dialog = await fillCancel('Wrong amount', '247');
    expect(
      await within(dialog).findByText('Bill 2026-27/000513 has a payment and cannot be cancelled.'),
    ).toBeInTheDocument();
  });

  it('a bill cancelled meanwhile: the dialog says so and shows the new number', async () => {
    let live = 247;
    const s = server({
      [`GET ${PATH}`]: () => json(chargeDetails({ liveBills: live })),
      [`POST ${PATH}/cancel`]: () => {
        live = 246;
        return problem(400, 'VALIDATION_FAILED', {
          fieldErrors: [{ field: 'confirmLiveBills', messageKey: 'validation.confirmBills', message: 'x' }],
        });
      },
    });
    renderApp(<OneTimeChargeScreen id={CHARGE_ID} />, { fetch: s.fetch });
    const dialog = await fillCancel('Wrong amount', '247');
    expect(
      await within(dialog).findByText('The number of live bills changed. Check it and type it again.'),
    ).toBeInTheDocument();
    await waitFor(() => expect(dialog).toHaveTextContent('All 246 live bills of this charge are cancelled.'));
  });

  it('without BILLING_MANAGE there is no cancel; a charge that does not exist says so (AC-8.2, 8.3)', async () => {
    const viewer = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW'] };
    const first = renderApp(<OneTimeChargeScreen id={CHARGE_ID} />, { fetch: server({}, viewer).fetch });
    await screen.findByTestId('charge-title');
    expect(screen.queryByRole('button', { name: 'Cancel whole charge' })).not.toBeInTheDocument();
    first.unmount();
    const s = server({ [`GET ${PATH}`]: () => problem(404, 'NOT_FOUND') });
    renderApp(<OneTimeChargeScreen id={CHARGE_ID} />, { fetch: s.fetch });
    expect(await screen.findByText('This one-time charge does not exist.')).toBeInTheDocument();
  });
});
