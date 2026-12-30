import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { bill } from './billTestData';
import { BillScreen } from './BillScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'BILLING_MANAGE', 'BILLS_VIEW'] };
const committee = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW'] };

const withFee = (extra: Record<string, unknown> = {}) =>
  bill({
    total: '3891.12',
    lines: [
      {
        lineNo: 1,
        headName: 'Maintenance',
        method: 'FIXED_PER_FLAT',
        quantity: '1.00',
        rate: '3837.50',
        amount: '3837.50',
        source: 'CHARGE_HEAD',
      },
      { lineNo: 2, headName: 'Late fee', source: 'PENALTY', amount: '53.62' },
    ],
    lateFeeRule: { method: 'SIMPLE_INTEREST', rate: '12.00', graceDays: 0 },
    lateFeeItems: [
      { billNumber: '2026-27/000001', days: 34, countedTo: '2027-01-19', amount: '37.31' },
      { billNumber: '2026-27/000002', days: 15, countedTo: '2027-01-31', amount: '16.31' },
    ],
    ...extra,
  });

describe('late fee on the bill (F-005 US-11, US-12)', () => {
  it('shows the late fee line, the rule in words and how it was worked out', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/bills/b1': () => json(withFee()) });
    renderApp(<BillScreen id="b1" />, { fetch: s.fetch });
    expect(await screen.findByText('Late fee', { selector: 'td' })).toBeInTheDocument();
    expect(screen.getByTestId('bill-total')).toHaveTextContent('₹3,891.12');
    expect(screen.getByTestId('late-fee-rule')).toHaveTextContent(
      'simple interest 12.00 percent a year, counted per day from the day after the due date, 0 grace days',
    );
    const how = screen.getByTestId('late-fee-details');
    expect(within(how).getByText('2026-27/000001')).toBeInTheDocument();
    expect(within(how).getByText('34')).toBeInTheDocument();
    expect(within(how).getByText('₹37.31')).toBeInTheDocument();
    expect(within(how).getByText('₹16.31')).toBeInTheDocument();
  });

  it('shows the late bills a resident may not see as one last row with the amount only (B-052)', async () => {
    const label = 'Earlier dues of the flat';
    const resident = { ...ME, roles: ['TENANT'], permissions: ['PROFILE_OWN', 'MY_BILLS'] };
    const own = { billNumber: '2026-27/000002', days: 15, countedTo: '2027-01-31', amount: '16.31' };
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/my-bills/b1': () => json(withFee({ lateFeeItems: [own], earlierDuesAmount: '37.31' })),
      'GET /api/v1/my-bills/b2': () => json(withFee({ lateFeeItems: [], earlierDuesAmount: '53.62' })),
    });
    const { unmount } = renderApp(<BillScreen id="b1" mode="mine" />, { fetch: s.fetch });
    const row = await screen.findByTestId('late-fee-earlier');
    expect(row).toHaveTextContent(`${label}₹37.31`);
    const rows = within(screen.getByTestId('late-fee-details')).getAllByRole('row');
    expect(rows).toHaveLength(3); // the heading, his own late bill, the sum
    expect(rows[2]).toBe(row);
    unmount();
    // nothing of it is his: the sum is the only row
    renderApp(<BillScreen id="b2" mode="mine" />, { fetch: s.fetch });
    expect(await screen.findByTestId('late-fee-earlier')).toHaveTextContent(`${label}₹53.62`);
    expect(within(screen.getByTestId('late-fee-details')).getAllByRole('row')).toHaveLength(2);
  });

  it('has no row for earlier dues when every late bill has its own (B-052)', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/bills/b1': () => json(withFee()) });
    renderApp(<BillScreen id="b1" />, { fetch: s.fetch });
    expect(await screen.findByText('2026-27/000002')).toBeInTheDocument();
    expect(screen.queryByTestId('late-fee-earlier')).toBeNull();
  });

  it('waives the late fee with a reason (BILLING_MANAGE only)', async () => {
    let waived = false;
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/bills/b1': () =>
        json(
          waived
            ? withFee({
                lateFeeWaiver: {
                  amount: '53.62',
                  reason: 'abcde',
                  waivedByName: 'Asha Patil',
                  waivedAt: '2027-02-02T05:00:00Z',
                },
              })
            : withFee(),
        ),
      'POST /api/v1/bills/b1/waive-late-fee': () => {
        waived = true;
        return json(
          withFee({
            lateFeeWaiver: {
              amount: '53.62',
              reason: 'Committee decision',
              waivedByName: 'Asha Patil',
              waivedAt: '2027-02-02T05:00:00Z',
            },
          }),
        );
      },
    });
    renderApp(<BillScreen id="b1" />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Waive late fee' }));
    const dialog = await screen.findByRole('alertdialog');
    expect(within(dialog).getByText(/The bill itself stays as it is/)).toBeInTheDocument();
    await userEvent.type(within(dialog).getByLabelText(/Reason/), 'abc');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Waive late fee' }));
    expect(await within(dialog).findByText('This text is too long or too short')).toBeInTheDocument();
    expect(s.count('POST /api/v1/bills/b1/waive-late-fee')).toBe(0);
    await userEvent.type(within(dialog).getByLabelText(/Reason/), 'de');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Waive late fee' }));
    expect(await screen.findByTestId('late-fee-waiver')).toHaveTextContent('Late fee waived −₹53.62');
    expect(s.calls.find((c) => c.key === 'POST /api/v1/bills/b1/waive-late-fee')!.body).toEqual({ reason: 'abcde' });
  });

  it('stays in the dialog when the server refuses', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/bills/b1': () => json(withFee()),
      'POST /api/v1/bills/b1/waive-late-fee': () => problem(409, 'LATE_FEE_ALREADY_WAIVED'),
    });
    renderApp(<BillScreen id="b1" />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Waive late fee' }));
    const dialog = await screen.findByRole('alertdialog');
    await userEvent.type(within(dialog).getByLabelText(/Reason/), 'Committee decision');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Waive late fee' }));
    expect(await within(dialog).findByRole('alert')).toBeInTheDocument();
    expect(screen.getByRole('alertdialog')).toBeInTheDocument();
  });

  it('offers no waiver without BILLING_MANAGE, for a waived bill, or without a late fee', async () => {
    const s1 = fakeServer({ 'GET /api/v1/me': () => json(committee), 'GET /api/v1/bills/b1': () => json(withFee()) });
    const first = renderApp(<BillScreen id="b1" />, { fetch: s1.fetch });
    await screen.findByTestId('bill-number');
    expect(screen.queryByRole('button', { name: 'Waive late fee' })).not.toBeInTheDocument();
    first.unmount();
    const s2 = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/bills/b1': () =>
        json(
          withFee({
            lateFeeWaiver: { amount: '53.62', reason: 'Done', waivedByName: 'A', waivedAt: '2027-02-02T05:00:00Z' },
          }),
        ),
    });
    const second = renderApp(<BillScreen id="b1" />, { fetch: s2.fetch });
    await screen.findByTestId('late-fee-waiver');
    expect(screen.queryByRole('button', { name: 'Waive late fee' })).not.toBeInTheDocument();
    second.unmount();
    renderApp(<BillScreen id="b1" />, {
      fetch: fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/bills/b1': () => json(bill()) }).fetch,
    });
    await screen.findByTestId('bill-number');
    expect(screen.queryByRole('button', { name: 'Waive late fee' })).not.toBeInTheDocument();
  });

  it('tells in the cancel dialog that the late fee of this bill sits on later bills', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/bills/b1': () =>
        json(bill({ lateFeesElsewhere: [{ billId: 'b2', billNumber: '2026-27/000002', amount: '18.92' }] })),
    });
    renderApp(<BillScreen id="b1" />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Cancel bill' }));
    expect(await screen.findByTestId('late-fee-elsewhere')).toHaveTextContent('2026-27/000002 (₹18.92)');
  });
});
