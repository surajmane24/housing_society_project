import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { BillingSettingsScreen } from './BillingSettingsScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'BILLING_MANAGE', 'BILLS_VIEW'] };
const defaults = {
  autoBilling: false,
  billDay: 1,
  dueDays: 15,
  billNote: '',
  billsExist: false,
  firstOpenMonth: '2026-12',
  activeHeadCount: 0,
};

describe('billing settings (S-19, AC-4.1 to 4.6)', () => {
  it('shows the defaults when nothing was ever saved', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/billing-settings': () => json(defaults) });
    renderApp(<BillingSettingsScreen />, { fetch: s.fetch });
    expect(await screen.findByLabelText(/Bill day of the month/)).toHaveValue('1');
    expect(screen.getByLabelText(/Days to pay/)).toHaveValue('15');
    expect(screen.getByLabelText('First billing month')).toHaveValue('');
    expect(await screen.findByRole('link', { name: 'Charge heads' })).toBeInTheDocument();
  });

  it('refuses a bill day of 29 next to the field and sends nothing', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/billing-settings': () => json(defaults) });
    renderApp(<BillingSettingsScreen />, { fetch: s.fetch });
    const day = await screen.findByLabelText(/Bill day of the month/);
    await userEvent.clear(day);
    await userEvent.type(day, '29');
    await userEvent.click(screen.getByRole('button', { name: 'Save settings' }));
    expect(await screen.findByText('This number is too large')).toBeInTheDocument();
    expect(s.count('PUT /api/v1/billing-settings')).toBe(0);
  });

  it('saves with the note lines and no version when never saved, then says so', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/billing-settings': () => json(defaults),
      'PUT /api/v1/billing-settings': () => json({ ...defaults, billNote: 'a\nb', version: 0 }),
    });
    renderApp(<BillingSettingsScreen />, { fetch: s.fetch });
    const note = await screen.findByLabelText('Note on every bill');
    await userEvent.type(note, 'a{Enter}b');
    await userEvent.click(screen.getByRole('button', { name: 'Save settings' }));
    expect(await screen.findByText('The billing settings are saved.')).toBeInTheDocument();
    const body = s.calls.find((c) => c.key === 'PUT /api/v1/billing-settings')!.body as Record<string, unknown>;
    expect(body).toMatchObject({
      billDay: 1,
      dueDays: 15,
      billNote: 'a\nb',
      autoBilling: false,
      firstBillingMonth: null,
    });
    expect(body).not.toHaveProperty('version');
  });

  it('locks the first month once bills exist and says why', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/billing-settings': () =>
        json({ ...defaults, billsExist: true, firstBillingMonth: '2026-12', version: 2 }),
    });
    renderApp(<BillingSettingsScreen />, { fetch: s.fetch });
    const month = await screen.findByLabelText('First billing month');
    expect(month).toBeDisabled();
    expect(screen.getByText('Bills exist, so the first month cannot be changed.')).toBeInTheDocument();
  });

  it('lists what is missing when automatic billing cannot be switched on', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/billing-settings': () => json({ ...defaults, version: 1 }),
      'PUT /api/v1/billing-settings': () =>
        problem(409, 'BILLING_NOT_READY', { missing: ['FIRST_BILLING_MONTH', 'ACTIVE_HEAD'] }),
    });
    renderApp(<BillingSettingsScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByLabelText(/Make the bills automatically/));
    await userEvent.click(screen.getByRole('button', { name: 'Save settings' }));
    expect(await screen.findByText('the first billing month')).toBeInTheDocument();
    expect(screen.getByText('at least one active charge head')).toBeInTheDocument();
  });

  it('on a conflict shows the current values from the server and a message', async () => {
    let version = 1;
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/billing-settings': () => json({ ...defaults, version, billDay: version === 1 ? 1 : 5 }),
      'PUT /api/v1/billing-settings': () => {
        version = 2;
        return problem(409, 'CONCURRENT_MODIFICATION');
      },
    });
    renderApp(<BillingSettingsScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Save settings' }));
    expect(await screen.findByText(/Somebody else changed the settings/)).toBeInTheDocument();
    await waitFor(() => expect(screen.getByLabelText(/Bill day of the month/)).toHaveValue('5'));
  });
});
